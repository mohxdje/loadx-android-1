package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.core.model.AccountStatus
import com.example.core.model.AccountType
import com.example.core.model.AdminRecord
import com.example.core.model.AdminRole
import com.example.core.model.AuthenticatedSession
import com.example.core.model.UserProfile
import com.example.core.validation.AuthValidator
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed class AuthFailureReason : Exception() {
    data object InvalidCredentials : AuthFailureReason()
    data object UserNotFound : AuthFailureReason()
    data object EmailAlreadyInUse : AuthFailureReason()
    data object WeakPassword : AuthFailureReason()
    data object NetworkError : AuthFailureReason()
    data object TooManyRequests : AuthFailureReason()
    data object AccountSuspended : AuthFailureReason()
    data object AccountBanned : AuthFailureReason()
    data object AdminEmailNotVerified : AuthFailureReason()
    data object AdminUnauthorized : AuthFailureReason()
    data object AdminRoleMismatch : AuthFailureReason()
    data object EmailPasswordProviderDisabled : AuthFailureReason()
    data object SessionMissing : AuthFailureReason()
    data class Unexpected(val detail: String?) : AuthFailureReason()
}

class AuthRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val appContext: Context? = null
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        appContext = context.applicationContext
    )

    val currentUser: FirebaseUser?
        get() = auth.currentUser

    val authStateFlow: Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        db.collection(COLLECTION_USERS)
            .document(uid)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                } else {
                    null
                }
            }

    suspend fun registerUser(
        fullName: String,
        email: String,
        phoneNumber: String,
        password: String,
        accountType: AccountType
    ): Result<AuthenticatedSession.StandardUser> {
        val normalizedEmail = AuthValidator.normalizeEmail(email)
        val trimmedName = fullName.trim()
        val trimmedPhone = AuthValidator.normalizePhone(phoneNumber)

        return try {
            val authResult = auth.createUserWithEmailAndPassword(normalizedEmail, password).await()
            val user = authResult.user ?: return Result.failure(AuthFailureReason.SessionMissing)

            runCatching {
                user.updateProfile(
                    userProfileChangeRequest { displayName = trimmedName }
                ).await()
            }

            val profile = UserProfile(
                uid = user.uid,
                fullName = trimmedName,
                email = normalizedEmail,
                phoneNumber = trimmedPhone,
                accountType = accountType.firestoreValue,
                emailVerified = user.isEmailVerified,
                accountStatus = if (user.isEmailVerified) {
                    AccountStatus.ACTIVE.firestoreValue
                } else {
                    AccountStatus.PENDING_VERIFICATION.firestoreValue
                }
            )

            val docPath = "$COLLECTION_USERS/${user.uid}"
            try {
                db.document(docPath).set(profile.toCreateMap()).await()
            } catch (firestoreEx: Exception) {
                if (firestoreEx is CancellationException) throw firestoreEx
                handleFirestoreError(firestoreEx, OperationType.CREATE, docPath)
                throw firestoreEx
            }

            // Send Firebase email verification after creating Auth + Firestore user profile
            user.sendEmailVerification().await()

            Result.success(
                AuthenticatedSession.StandardUser(
                    uid = user.uid,
                    email = normalizedEmail,
                    emailVerified = user.isEmailVerified,
                    profile = profile
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Registration failed", e)
            Result.failure(mapFirebaseException(e))
        }
    }

    suspend fun loginStandardUser(
        email: String,
        password: String
    ): Result<AuthenticatedSession.StandardUser> {
        val normalizedEmail = AuthValidator.normalizeEmail(email)
        return try {
            val result = auth.signInWithEmailAndPassword(normalizedEmail, password).await()
            val user = result.user ?: return Result.failure(AuthFailureReason.SessionMissing)

            user.reload().await()
            user.getIdToken(true).await()

            val profile = fetchOrSyncUserProfile(user)
            val status = profile?.resolvedAccountStatus()
            if (status == AccountStatus.SUSPENDED) {
                withContext(NonCancellable) { auth.signOut() }
                return Result.failure(AuthFailureReason.AccountSuspended)
            }
            if (status == AccountStatus.BANNED) {
                withContext(NonCancellable) { auth.signOut() }
                return Result.failure(AuthFailureReason.AccountBanned)
            }

            Result.success(
                AuthenticatedSession.StandardUser(
                    uid = user.uid,
                    email = user.email ?: normalizedEmail,
                    emailVerified = user.isEmailVerified,
                    profile = profile
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Standard login failed", e)
            Result.failure(mapFirebaseException(e))
        }
    }

    suspend fun loginExecutiveAdmin(
        email: String,
        password: String,
        selectedRole: AdminRole
    ): Result<AuthenticatedSession.ExecutiveAdmin> {
        val normalizedEmail = AuthValidator.normalizeEmail(email)
        return try {
            val result = auth.signInWithEmailAndPassword(normalizedEmail, password).await()
            val user = result.user ?: return Result.failure(AuthFailureReason.SessionMissing)

            user.reload().await()
            user.getIdToken(true).await()

            // Backend Firestore rules require email_verified == true for /admins/{uid}
            if (!user.isEmailVerified) {
                withContext(NonCancellable) { auth.signOut() }
                return Result.failure(AuthFailureReason.AdminEmailNotVerified)
            }

            val adminPath = "$COLLECTION_ADMINS/${user.uid}"
            val adminDoc = try {
                db.document(adminPath).get().await()
            } catch (firestoreEx: Exception) {
                if (firestoreEx is CancellationException) throw firestoreEx
                handleFirestoreError(firestoreEx, OperationType.GET, adminPath)
                withContext(NonCancellable) { auth.signOut() }
                return Result.failure(AuthFailureReason.AdminUnauthorized)
            }

            if (!adminDoc.exists()) {
                withContext(NonCancellable) { auth.signOut() }
                return Result.failure(AuthFailureReason.AdminUnauthorized)
            }

            val record = adminDoc.toObject(
                AdminRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val backendRole = record?.resolvedRole()
            if (record == null ||
                user.uid.isBlank() ||
                (record.uid.isNotBlank() && record.uid != user.uid) ||
                record.status != "ACTIVE" ||
                backendRole == null
            ) {
                withContext(NonCancellable) { auth.signOut() }
                return Result.failure(AuthFailureReason.AdminUnauthorized)
            }

            if (backendRole != selectedRole) {
                withContext(NonCancellable) { auth.signOut() }
                return Result.failure(AuthFailureReason.AdminRoleMismatch)
            }

            Result.success(
                AuthenticatedSession.ExecutiveAdmin(
                    uid = user.uid,
                    email = user.email ?: normalizedEmail,
                    emailVerified = true,
                    role = backendRole,
                    fullName = record.fullName.ifBlank { backendRole.name },
                    photoUrl = record.photoUrl
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Admin login failed", e)
            Result.failure(mapFirebaseException(e))
        }
    }

    suspend fun verifyActiveExecutiveSession(uid: String): AuthenticatedSession.ExecutiveAdmin? {
        val user = auth.currentUser ?: return null
        if (uid.isBlank() || user.uid != uid || !user.isEmailVerified) return null

        val adminPath = "$COLLECTION_ADMINS/$uid"
        return try {
            val doc = db.document(adminPath).get().await()
            if (!doc.exists()) return null
            val record = doc.toObject(
                AdminRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return null
            val role = record.resolvedRole() ?: return null
            if (record.status != "ACTIVE") return null
            if (record.uid.isNotBlank() && record.uid != user.uid) return null
            AuthenticatedSession.ExecutiveAdmin(
                uid = user.uid,
                email = user.email ?: record.email,
                emailVerified = true,
                role = role,
                fullName = record.fullName.ifBlank { role.name },
                photoUrl = record.photoUrl
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, adminPath)
            null
        }
    }

    suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        val normalizedEmail = AuthValidator.normalizeEmail(email)
        return try {
            auth.sendPasswordResetEmail(normalizedEmail).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Password reset email failed", e)
            Result.failure(mapFirebaseException(e))
        }
    }

    suspend fun resendVerificationEmail(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(AuthFailureReason.SessionMissing)
        return try {
            user.sendEmailVerification().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Resend verification email failed", e)
            Result.failure(mapFirebaseException(e))
        }
    }

    suspend fun refreshAndSyncEmailVerification(): Result<Boolean> {
        val user = auth.currentUser ?: return Result.failure(AuthFailureReason.SessionMissing)
        return try {
            user.reload().await()
            val refreshedUser = auth.currentUser ?: return Result.failure(AuthFailureReason.SessionMissing)
            refreshedUser.getIdToken(true).await()

            if (refreshedUser.isEmailVerified) {
                val docPath = "$COLLECTION_USERS/${refreshedUser.uid}"
                val doc = try {
                    db.document(docPath).get().await()
                } catch (firestoreEx: Exception) {
                    if (firestoreEx is CancellationException) throw firestoreEx
                    handleFirestoreError(firestoreEx, OperationType.GET, docPath)
                    null
                }
                if (doc != null && doc.exists()) {
                    val alreadyVerified = doc.getBoolean("emailVerified") == true
                    val currentStatus = doc.getString("accountStatus")
                    if (!alreadyVerified || currentStatus == AccountStatus.PENDING_VERIFICATION.firestoreValue) {
                        val updates = mutableMapOf<String, Any>(
                            "emailVerified" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (currentStatus == AccountStatus.PENDING_VERIFICATION.firestoreValue) {
                            updates["accountStatus"] = AccountStatus.ACTIVE.firestoreValue
                        }
                        try {
                            db.document(docPath).update(updates).await()
                        } catch (firestoreEx: Exception) {
                            if (firestoreEx is CancellationException) throw firestoreEx
                            handleFirestoreError(firestoreEx, OperationType.UPDATE, docPath)
                        }
                    }
                }
            }
            Result.success(refreshedUser.isEmailVerified)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Verification status refresh failed", e)
            Result.failure(mapFirebaseException(e))
        }
    }

    suspend fun fetchOrSyncUserProfile(user: FirebaseUser): UserProfile? {
        val docPath = "$COLLECTION_USERS/${user.uid}"
        return try {
            val snapshot = db.document(docPath).get().await()
            if (!snapshot.exists()) return null

            val profile = snapshot.toObject(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return null

            if (user.isEmailVerified && (!profile.emailVerified ||
                    profile.accountStatus == AccountStatus.PENDING_VERIFICATION.firestoreValue)
            ) {
                val updates = mutableMapOf<String, Any>(
                    "emailVerified" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (profile.accountStatus == AccountStatus.PENDING_VERIFICATION.firestoreValue) {
                    updates["accountStatus"] = AccountStatus.ACTIVE.firestoreValue
                }
                db.document(docPath).update(updates).await()
                return profile.copy(
                    emailVerified = true,
                    accountStatus = if (profile.accountStatus == AccountStatus.PENDING_VERIFICATION.firestoreValue) {
                        AccountStatus.ACTIVE.firestoreValue
                    } else {
                        profile.accountStatus
                    }
                )
            }
            profile
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            null
        }
    }

    suspend fun syncFcmToken(uid: String, languageCode: String) {
        val ctx = appContext ?: return
        if (uid.isBlank()) return
        NotificationRepositorySupport.syncCurrentFcmToken(
            db = db,
            context = ctx,
            uid = uid,
            languageCode = languageCode,
            onError = ::handleFirestoreError
        )
    }

    suspend fun signOut() {
        val currentUid = auth.currentUser?.uid.orEmpty()
        withContext(NonCancellable) {
            if (currentUid.isNotBlank()) {
                NotificationRepositorySupport.deactivateCurrentDeviceToken(db, currentUid)
            }
            auth.signOut()
        }
    }

    private fun mapFirebaseException(e: Exception): AuthFailureReason {
        return when (e) {
            is FirebaseAuthWeakPasswordException -> AuthFailureReason.WeakPassword
            is FirebaseAuthUserCollisionException -> AuthFailureReason.EmailAlreadyInUse
            is FirebaseAuthInvalidUserException -> AuthFailureReason.UserNotFound
            is FirebaseAuthInvalidCredentialsException -> AuthFailureReason.InvalidCredentials
            is FirebaseNetworkException -> AuthFailureReason.NetworkError
            is FirebaseTooManyRequestsException -> AuthFailureReason.TooManyRequests
            is FirebaseFirestoreException -> AuthFailureReason.Unexpected(e.localizedMessage)
            else -> {
                val msg = e.message.orEmpty()
                if (msg.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ||
                    msg.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true)
                ) {
                    AuthFailureReason.EmailPasswordProviderDisabled
                } else {
                    AuthFailureReason.Unexpected(e.localizedMessage)
                }
            }
        }
    }

    companion object {
        private const val TAG = "AuthRepository"
        const val COLLECTION_USERS = "users"
        const val COLLECTION_ADMINS = "admins"
    }
}
