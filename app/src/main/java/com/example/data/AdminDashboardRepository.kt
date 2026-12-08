package com.example.data

import android.content.Context
import com.example.R
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.core.model.AccountStatus
import com.example.core.model.AdminActivityLog
import com.example.core.model.AdminNotification
import com.example.core.model.AuthenticatedSession
import com.example.core.model.BackupJob
import com.example.core.model.BackupRecord
import com.example.core.model.ChangeRequestStatus
import com.example.core.model.CommissionPaymentStatus
import com.example.core.model.CommissionRecord
import com.example.core.model.Complaint
import com.example.core.model.ComplaintStatus
import com.example.core.model.FirebaseServiceKey
import com.example.core.model.Operation
import com.example.core.model.OperationStatus
import com.example.core.model.ServiceStatus
import com.example.core.model.SupportTicket
import com.example.core.model.SupportTicketStatus
import com.example.core.model.SystemEvent
import com.example.core.model.SystemServiceHealth
import com.example.core.model.UserProfile
import com.example.core.model.Vehicle
import com.example.core.model.VehicleChangeRequest
import com.example.core.model.VehicleStatus
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.system.measureTimeMillis

sealed interface StreamResult<out T> {
    data object Loading : StreamResult<Nothing>
    data class Data<T>(val items: List<T>) : StreamResult<T>
    data class Error(val message: String) : StreamResult<Nothing>
}

class AdminDashboardRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireVerifiedAdminUid(session: AuthenticatedSession.ExecutiveAdmin): String {
        val currentUser = auth.currentUser
            ?: throw IllegalStateException("Authenticated Firebase session missing.")
        if (currentUser.uid.isBlank() || currentUser.uid != session.uid || !currentUser.isEmailVerified) {
            throw IllegalStateException("Executive administrator verification check failed.")
        }
        return currentUser.uid
    }

    private fun <T : Any> observeCollection(
        collectionPath: String,
        clazz: Class<T>,
        orderByField: String? = "createdAt",
        descending: Boolean = true
    ): Flow<StreamResult<T>> {
        val baseQuery: Query = if (orderByField != null) {
            db.collection(collectionPath).orderBy(
                orderByField,
                if (descending) Query.Direction.DESCENDING else Query.Direction.ASCENDING
            )
        } else {
            db.collection(collectionPath)
        }
        return baseQuery.snapshots()
            .map<_, StreamResult<T>> { snapshot ->
                val list = snapshot.documents.mapNotNull { doc ->
                    doc.toObject(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                StreamResult.Data(list)
            }
            .catch { error ->
                val causes = generateSequence(error) { it.cause }
                val firestoreEx = causes.firstOrNull { it is FirebaseFirestoreException }
                if (error is CancellationException && firestoreEx == null) {
                    throw error
                }
                handleFirestoreError(error, OperationType.LIST, collectionPath)
                emit(
                    StreamResult.Error(
                        firestoreEx?.localizedMessage ?: error.localizedMessage ?: "Firestore read error"
                    )
                )
            }
    }

    fun observeUsers(): Flow<StreamResult<UserProfile>> =
        observeCollection(COLLECTION_USERS, UserProfile::class.java, orderByField = "registrationDate")

    fun observeVehicles(): Flow<StreamResult<Vehicle>> =
        observeCollection(COLLECTION_VEHICLES, Vehicle::class.java)

    fun observeVehicleChangeRequests(): Flow<StreamResult<VehicleChangeRequest>> =
        observeCollection(COLLECTION_VEHICLE_CHANGE_REQUESTS, VehicleChangeRequest::class.java)

    fun observeOperations(): Flow<StreamResult<Operation>> =
        observeCollection(COLLECTION_OPERATIONS, Operation::class.java)

    fun observeCommissionRecords(): Flow<StreamResult<CommissionRecord>> =
        observeCollection(COLLECTION_COMMISSIONS, CommissionRecord::class.java)

    fun observeComplaints(): Flow<StreamResult<Complaint>> =
        observeCollection(COLLECTION_COMPLAINTS, Complaint::class.java)

    fun observeSupportTickets(): Flow<StreamResult<SupportTicket>> =
        observeCollection(COLLECTION_SUPPORT_TICKETS, SupportTicket::class.java)

    fun observeActivityLogs(): Flow<StreamResult<AdminActivityLog>> =
        observeCollection(COLLECTION_ACTIVITY_LOGS, AdminActivityLog::class.java)

    fun observeSystemEvents(): Flow<StreamResult<SystemEvent>> =
        observeCollection(COLLECTION_SYSTEM_EVENTS, SystemEvent::class.java)

    fun observeBackups(): Flow<StreamResult<BackupRecord>> =
        observeCollection(COLLECTION_BACKUPS, BackupRecord::class.java)

    fun observeBackupJobs(): Flow<StreamResult<BackupJob>> =
        observeCollection(COLLECTION_BACKUP_JOBS, BackupJob::class.java)

    fun observeAdminNotifications(): Flow<StreamResult<AdminNotification>> =
        observeCollection(COLLECTION_ADMIN_NOTIFICATIONS, AdminNotification::class.java)

    private fun WriteBatch.appendAuditLog(
        admin: AuthenticatedSession.ExecutiveAdmin,
        actionPerformed: String,
        targetCollection: String,
        targetDocumentId: String,
        targetLabel: String,
        reason: String,
        result: String = "SUCCESS"
    ) {
        val logRef = db.collection(COLLECTION_ACTIVITY_LOGS).document()
        val payload = mapOf(
            "adminUid" to admin.uid,
            "adminName" to admin.fullName,
            "adminRole" to admin.role.firestoreValue,
            "actionPerformed" to actionPerformed,
            "targetCollection" to targetCollection,
            "targetDocumentId" to targetDocumentId,
            "targetLabel" to targetLabel.take(160),
            "reason" to reason.trim().take(500),
            "result" to result,
            "createdAt" to FieldValue.serverTimestamp()
        )
        set(logRef, payload)
    }

    private fun WriteBatch.appendUserNotification(
        userId: String,
        title: String,
        message: String,
        category: String,
        reason: String,
        relatedId: String?,
        admin: AuthenticatedSession.ExecutiveAdmin
    ) {
        val notifRef = db.collection(COLLECTION_USERS)
            .document(userId)
            .collection(SUBCOLLECTION_NOTIFICATIONS)
            .document()
        val payload = buildMap<String, Any> {
            put("userId", userId)
            put("title", title.take(140))
            put("message", message.take(1000))
            put("category", category)
            put("reason", reason.trim().take(500))
            if (!relatedId.isNullOrBlank()) {
                put("relatedId", relatedId.take(128))
            }
            put("read", false)
            put("createdByAdminUid", admin.uid)
            put("createdByRole", admin.role.firestoreValue)
            put("createdAt", FieldValue.serverTimestamp())
        }
        set(notifRef, payload)
    }

    suspend fun updateUserAccountStatus(
        admin: AuthenticatedSession.ExecutiveAdmin,
        user: UserProfile,
        newStatus: AccountStatus,
        reason: String,
        notificationTitle: String,
        notificationMessage: String
    ): Result<Unit> {
        val cleanReason = reason.trim()
        if (cleanReason.length < 3) {
            return Result.failure(IllegalArgumentException("Reason must be at least 3 characters."))
        }
        val path = "$COLLECTION_USERS/${user.uid}"
        return try {
            val adminUid = requireVerifiedAdminUid(admin)
            val batch = db.batch()
            batch.update(
                db.document(path),
                mapOf(
                    "accountStatus" to newStatus.firestoreValue,
                    "statusReason" to cleanReason.take(500),
                    "lastAdminActionBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.appendUserNotification(
                userId = user.uid,
                title = notificationTitle,
                message = notificationMessage,
                category = "ACCOUNT_STATUS",
                reason = cleanReason,
                relatedId = user.uid,
                admin = admin
            )
            batch.appendAuditLog(
                admin = admin,
                actionPerformed = "USER_STATUS_${newStatus.firestoreValue}",
                targetCollection = COLLECTION_USERS,
                targetDocumentId = user.uid,
                targetLabel = user.fullName.ifBlank { user.email },
                reason = cleanReason
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reviewVehicleChangeRequest(
        admin: AuthenticatedSession.ExecutiveAdmin,
        request: VehicleChangeRequest,
        approve: Boolean,
        reason: String,
        notificationTitle: String,
        notificationMessage: String
    ): Result<Unit> {
        val cleanReason = reason.trim()
        if (cleanReason.length < 3) {
            return Result.failure(IllegalArgumentException("Reason must be at least 3 characters."))
        }
        val reqPath = "$COLLECTION_VEHICLE_CHANGE_REQUESTS/${request.id}"
        return try {
            val adminUid = requireVerifiedAdminUid(admin)
            val batch = db.batch()
            val newReqStatus = if (approve) {
                ChangeRequestStatus.APPROVED.firestoreValue
            } else {
                ChangeRequestStatus.REJECTED.firestoreValue
            }
            val reqUpdates = mutableMapOf<String, Any>(
                "status" to newReqStatus,
                "reviewedByUid" to adminUid,
                "reviewedByRole" to admin.role.firestoreValue,
                "reviewedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!approve) {
                reqUpdates["rejectionReason"] = cleanReason.take(500)
            }
            batch.update(db.document(reqPath), reqUpdates)

            if (approve && request.vehicleId.isNotBlank()) {
                val vehRef = db.collection(COLLECTION_VEHICLES).document(request.vehicleId)
                batch.update(
                    vehRef,
                    mapOf(
                        "plateNumber" to request.requestedPlateNumber,
                        "vehicleType" to request.requestedVehicleType,
                        "brandModel" to request.requestedBrandModel,
                        "capacityKg" to request.requestedCapacityKg,
                        "imageUrls" to request.requestedImageUrls,
                        "status" to VehicleStatus.APPROVED.firestoreValue,
                        "reviewedByUid" to adminUid,
                        "reviewedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (request.driverUid.isNotBlank()) {
                batch.appendUserNotification(
                    userId = request.driverUid,
                    title = notificationTitle,
                    message = notificationMessage,
                    category = "VEHICLE_REVIEW",
                    reason = cleanReason,
                    relatedId = request.vehicleId.ifBlank { request.id },
                    admin = admin
                )
            }

            batch.appendAuditLog(
                admin = admin,
                actionPerformed = if (approve) "APPROVE_VEHICLE_CHANGE" else "REJECT_VEHICLE_CHANGE",
                targetCollection = COLLECTION_VEHICLE_CHANGE_REQUESTS,
                targetDocumentId = request.id,
                targetLabel = "${request.driverName} (${request.requestedPlateNumber})",
                reason = cleanReason
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, reqPath)
            Result.failure(e)
        }
    }

    suspend fun reviewVehicleStatus(
        admin: AuthenticatedSession.ExecutiveAdmin,
        vehicle: Vehicle,
        newStatus: VehicleStatus,
        reason: String,
        notificationTitle: String,
        notificationMessage: String
    ): Result<Unit> {
        val cleanReason = reason.trim()
        if (cleanReason.length < 3) {
            return Result.failure(IllegalArgumentException("Reason must be at least 3 characters."))
        }
        val path = "$COLLECTION_VEHICLES/${vehicle.id}"
        return try {
            val adminUid = requireVerifiedAdminUid(admin)
            val batch = db.batch()
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.firestoreValue,
                "reviewedByUid" to adminUid,
                "reviewedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newStatus == VehicleStatus.REJECTED || newStatus == VehicleStatus.SUSPENDED) {
                updates["rejectionReason"] = cleanReason.take(500)
            }
            batch.update(db.document(path), updates)

            if (vehicle.driverUid.isNotBlank()) {
                batch.appendUserNotification(
                    userId = vehicle.driverUid,
                    title = notificationTitle,
                    message = notificationMessage,
                    category = "VEHICLE_REVIEW",
                    reason = cleanReason,
                    relatedId = vehicle.id,
                    admin = admin
                )
            }

            batch.appendAuditLog(
                admin = admin,
                actionPerformed = "VEHICLE_STATUS_${newStatus.firestoreValue}",
                targetCollection = COLLECTION_VEHICLES,
                targetDocumentId = vehicle.id,
                targetLabel = vehicle.plateNumber,
                reason = cleanReason
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOperationInvestigation(
        admin: AuthenticatedSession.ExecutiveAdmin,
        operation: Operation,
        investigationNotes: String,
        newStatus: OperationStatus?,
        reason: String
    ): Result<Unit> {
        val cleanReason = reason.trim()
        if (cleanReason.length < 3) {
            return Result.failure(IllegalArgumentException("Reason must be at least 3 characters."))
        }
        val path = "$COLLECTION_OPERATIONS/${operation.id}"
        return try {
            requireVerifiedAdminUid(admin)
            val batch = db.batch()
            val updates = mutableMapOf<String, Any>(
                "adminInvestigationNotes" to investigationNotes.trim().take(1500),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newStatus != null && newStatus != operation.resolvedStatus()) {
                updates["status"] = newStatus.firestoreValue
                if (newStatus == OperationStatus.CANCELLED) {
                    updates["cancellationReason"] = cleanReason.take(500)
                }
            }
            batch.update(db.document(path), updates)
            batch.appendAuditLog(
                admin = admin,
                actionPerformed = if (newStatus == OperationStatus.CANCELLED) {
                    "CANCEL_OPERATION"
                } else {
                    "INVESTIGATE_OPERATION"
                },
                targetCollection = COLLECTION_OPERATIONS,
                targetDocumentId = operation.id,
                targetLabel = "${operation.originWilaya} -> ${operation.destinationWilaya}",
                reason = cleanReason
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markCommissionCollected(
        admin: AuthenticatedSession.ExecutiveAdmin,
        record: CommissionRecord,
        reason: String
    ): Result<Unit> {
        val cleanReason = reason.trim()
        if (cleanReason.length < 3) {
            return Result.failure(IllegalArgumentException("Reason must be at least 3 characters."))
        }
        if (!record.confirmedByBothParties) {
            return Result.failure(IllegalStateException("Commission is not dual-confirmed by both parties."))
        }
        val path = "$COLLECTION_COMMISSIONS/${record.id}"
        return try {
            val adminUid = requireVerifiedAdminUid(admin)
            val batch = db.batch()
            batch.update(
                db.document(path),
                mapOf(
                    "paymentStatus" to CommissionPaymentStatus.COLLECTED.firestoreValue,
                    "collectedAt" to FieldValue.serverTimestamp(),
                    "recordedByAdminUid" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.appendAuditLog(
                admin = admin,
                actionPerformed = "COLLECT_COMMISSION",
                targetCollection = COLLECTION_COMMISSIONS,
                targetDocumentId = record.id,
                targetLabel = "${record.payerName} (${record.billingMonth})",
                reason = cleanReason
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateComplaintDecision(
        admin: AuthenticatedSession.ExecutiveAdmin,
        complaint: Complaint,
        newStatus: ComplaintStatus,
        responseMessage: String,
        decisionNote: String,
        notificationTitle: String
    ): Result<Unit> {
        val cleanDecision = decisionNote.trim()
        if (cleanDecision.length < 3) {
            return Result.failure(IllegalArgumentException("Decision reason must be at least 3 characters."))
        }
        val path = "$COLLECTION_COMPLAINTS/${complaint.id}"
        return try {
            val adminUid = requireVerifiedAdminUid(admin)
            val batch = db.batch()
            batch.update(
                db.document(path),
                mapOf(
                    "status" to newStatus.firestoreValue,
                    "adminResponse" to responseMessage.trim().take(1500),
                    "decisionNote" to cleanDecision.take(1000),
                    "handledByUid" to adminUid,
                    "handledByRole" to admin.role.firestoreValue,
                    "handledAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (complaint.reporterUid.isNotBlank()) {
                batch.appendUserNotification(
                    userId = complaint.reporterUid,
                    title = notificationTitle,
                    message = responseMessage.trim().ifBlank { cleanDecision },
                    category = "COMPLAINT_UPDATE",
                    reason = cleanDecision,
                    relatedId = complaint.id,
                    admin = admin
                )
            }
            batch.appendAuditLog(
                admin = admin,
                actionPerformed = "COMPLAINT_${newStatus.firestoreValue}",
                targetCollection = COLLECTION_COMPLAINTS,
                targetDocumentId = complaint.id,
                targetLabel = complaint.subject,
                reason = cleanDecision
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSupportTicket(
        admin: AuthenticatedSession.ExecutiveAdmin,
        ticket: SupportTicket,
        newStatus: SupportTicketStatus,
        replyMessage: String,
        reason: String,
        notificationTitle: String
    ): Result<Unit> {
        val cleanReason = reason.trim()
        if (cleanReason.length < 3) {
            return Result.failure(IllegalArgumentException("Reason must be at least 3 characters."))
        }
        val path = "$COLLECTION_SUPPORT_TICKETS/${ticket.id}"
        return try {
            val adminUid = requireVerifiedAdminUid(admin)
            val batch = db.batch()
            batch.update(
                db.document(path),
                mapOf(
                    "status" to newStatus.firestoreValue,
                    "adminReply" to replyMessage.trim().take(1500),
                    "assignedAdminUid" to adminUid,
                    "assignedAdminRole" to admin.role.firestoreValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (ticket.userUid.isNotBlank()) {
                batch.appendUserNotification(
                    userId = ticket.userUid,
                    title = notificationTitle,
                    message = replyMessage.trim().ifBlank { cleanReason },
                    category = "SUPPORT_UPDATE",
                    reason = cleanReason,
                    relatedId = ticket.id,
                    admin = admin
                )
            }
            batch.appendAuditLog(
                admin = admin,
                actionPerformed = "SUPPORT_TICKET_${newStatus.firestoreValue}",
                targetCollection = COLLECTION_SUPPORT_TICKETS,
                targetDocumentId = ticket.id,
                targetLabel = ticket.subject,
                reason = cleanReason
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun queueBackendBackupJob(
        admin: AuthenticatedSession.ExecutiveAdmin,
        jobType: String,
        targetBackupId: String?,
        schedule: String,
        reason: String
    ): Result<Unit> {
        val cleanReason = reason.trim()
        if (cleanReason.length < 3) {
            return Result.failure(IllegalArgumentException("Reason must be at least 3 characters."))
        }
        val jobRef = db.collection(COLLECTION_BACKUP_JOBS).document()
        return try {
            val adminUid = requireVerifiedAdminUid(admin)
            val batch = db.batch()
            val payload = buildMap<String, Any> {
                put("jobType", jobType)
                if (!targetBackupId.isNullOrBlank()) {
                    put("targetBackupId", targetBackupId.take(128))
                }
                put("schedule", schedule)
                put("retentionDays", 365)
                put("status", "PENDING_BACKEND_EXECUTION")
                put("reason", cleanReason.take(500))
                put("requestedByUid", adminUid)
                put("requestedByRole", admin.role.firestoreValue)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            batch.set(jobRef, payload)
            batch.appendAuditLog(
                admin = admin,
                actionPerformed = "QUEUE_$jobType",
                targetCollection = COLLECTION_BACKUP_JOBS,
                targetDocumentId = jobRef.id,
                targetLabel = targetBackupId ?: "WEEKLY_365D_BACKUP",
                reason = cleanReason
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "$COLLECTION_BACKUP_JOBS/${jobRef.id}")
            Result.failure(e)
        }
    }

    suspend fun markAdminNotificationRead(
        admin: AuthenticatedSession.ExecutiveAdmin,
        notificationId: String
    ): Result<Unit> {
        val path = "$COLLECTION_ADMIN_NOTIFICATIONS/$notificationId"
        return try {
            requireVerifiedAdminUid(admin)
            db.document(path).update("read", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Performs real runtime probes for Auth and Firestore against the live configured project,
     * and inspects backend telemetry in /systemHealth for Storage and FCM so unverified services
     * are never falsely displayed as operational.
     */
    suspend fun probeSystemHealth(admin: AuthenticatedSession.ExecutiveAdmin): List<SystemServiceHealth> {
        val results = mutableListOf<SystemServiceHealth>()

        // 1. Live Firebase Authentication probe
        var authError = ""
        var authStatus = ServiceStatus.OUTAGE
        val authLatency = measureTimeMillis {
            try {
                val user = auth.currentUser
                if (user == null) {
                    authStatus = ServiceStatus.OUTAGE
                    authError = "No active FirebaseAuth session."
                } else {
                    user.reload().await()
                    val token = user.getIdToken(true).await()
                    authStatus = if (user.isEmailVerified && !token.token.isNullOrBlank()) {
                        ServiceStatus.OPERATIONAL
                    } else {
                        authError = "Token unverified or empty."
                        ServiceStatus.DEGRADED
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                authStatus = ServiceStatus.OUTAGE
                authError = e.localizedMessage ?: "Firebase Auth probe failed."
            }
        }
        results.add(
            SystemServiceHealth(
                id = "auth",
                serviceKey = FirebaseServiceKey.AUTH.firestoreValue,
                status = authStatus.firestoreValue,
                latencyMs = authLatency,
                lastError = authError
            )
        )

        // 2. Live Cloud Firestore probe (server read on admins/{uid})
        var fsError = ""
        var fsStatus = ServiceStatus.OUTAGE
        val fsLatency = measureTimeMillis {
            try {
                val snap = db.collection(COLLECTION_ADMINS)
                    .document(admin.uid)
                    .get(Source.SERVER)
                    .await()
                fsStatus = if (snap.exists()) ServiceStatus.OPERATIONAL else ServiceStatus.DEGRADED
                if (!snap.exists()) fsError = "Admin record missing on server."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, "$COLLECTION_ADMINS/${admin.uid}")
                fsStatus = ServiceStatus.OUTAGE
                fsError = e.localizedMessage ?: "Firestore server probe failed."
            }
        }
        results.add(
            SystemServiceHealth(
                id = "firestore",
                serviceKey = FirebaseServiceKey.FIRESTORE.firestoreValue,
                status = fsStatus.firestoreValue,
                latencyMs = fsLatency,
                lastError = fsError
            )
        )

        // 3 & 4. Backend-reported telemetry for Storage & FCM (never assume OPERATIONAL if unverified)
        val backendTelemetry: Map<String, SystemServiceHealth> = try {
            val snap = db.collection(COLLECTION_SYSTEM_HEALTH).get(Source.SERVER).await()
            snap.documents.mapNotNull { doc ->
                doc.toObject(SystemServiceHealth::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.let { it.serviceKey to it }
            }.toMap()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, COLLECTION_SYSTEM_HEALTH)
            emptyMap()
        }

        val storageBucket = runCatching { FirebaseApp.getInstance().options.storageBucket }.getOrNull()
        val storageRecord = backendTelemetry[FirebaseServiceKey.STORAGE.firestoreValue]
        results.add(
            storageRecord ?: SystemServiceHealth(
                id = "storage",
                serviceKey = FirebaseServiceKey.STORAGE.firestoreValue,
                status = ServiceStatus.UNVERIFIED.firestoreValue,
                lastError = if (storageBucket.isNullOrBlank()) {
                    "Firebase Storage bucket is not provisioned or verified."
                } else {
                    "No backend storage health probe found in /systemHealth."
                }
            )
        )

        val fcmRecord = backendTelemetry[FirebaseServiceKey.FCM.firestoreValue]
        results.add(
            fcmRecord ?: SystemServiceHealth(
                id = "fcm",
                serviceKey = FirebaseServiceKey.FCM.firestoreValue,
                status = ServiceStatus.UNVERIFIED.firestoreValue,
                lastError = "No backend FCM delivery heartbeat found in /systemHealth."
            )
        )

        return results
    }

    companion object {
        const val COLLECTION_USERS = "users"
        const val SUBCOLLECTION_NOTIFICATIONS = "notifications"
        const val COLLECTION_ADMINS = "admins"
        const val COLLECTION_VEHICLES = "vehicles"
        const val COLLECTION_VEHICLE_CHANGE_REQUESTS = "vehicleChangeRequests"
        const val COLLECTION_OPERATIONS = "operations"
        const val COLLECTION_COMMISSIONS = "commissionRecords"
        const val COLLECTION_COMPLAINTS = "complaints"
        const val COLLECTION_SUPPORT_TICKETS = "supportTickets"
        const val COLLECTION_ACTIVITY_LOGS = "adminActivityLogs"
        const val COLLECTION_SYSTEM_HEALTH = "systemHealth"
        const val COLLECTION_SYSTEM_EVENTS = "systemEvents"
        const val COLLECTION_BACKUPS = "backups"
        const val COLLECTION_BACKUP_JOBS = "backupJobs"
        const val COLLECTION_ADMIN_NOTIFICATIONS = "adminNotifications"
    }
}
