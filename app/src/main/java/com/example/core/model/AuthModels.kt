package com.example.core.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AccountType(val firestoreValue: String) {
    DRIVER("DRIVER"),
    MERCHANT("MERCHANT"),
    CUSTOMER("CUSTOMER");

    companion object {
        fun fromFirestore(value: String?): AccountType? = when (value?.trim()?.uppercase()) {
            "INDIVIDUAL_CUSTOMER", "CUSTOMER" -> CUSTOMER
            else -> entries.firstOrNull { it.firestoreValue == value }
        }
    }
}

enum class AccountStatus(val firestoreValue: String) {
    PENDING_VERIFICATION("PENDING_VERIFICATION"),
    ACTIVE("ACTIVE"),
    SUSPENDED("SUSPENDED"),
    BANNED("BANNED");

    companion object {
        fun fromFirestore(value: String?): AccountStatus =
            entries.firstOrNull { it.firestoreValue == value } ?: PENDING_VERIFICATION
    }
}

enum class AdminRole(val firestoreValue: String) {
    CEO("CEO"),
    CTO("CTO"),
    CMO("CMO");

    companion object {
        fun fromFirestore(value: String?): AdminRole? =
            entries.firstOrNull { it.firestoreValue == value }
    }
}

enum class DriverAvailabilityStatus(val firestoreValue: String) {
    AVAILABLE("AVAILABLE"),
    ON_TRIP("ON_TRIP"),
    UNAVAILABLE("UNAVAILABLE");

    companion object {
        fun fromFirestore(value: String?): DriverAvailabilityStatus =
            entries.firstOrNull { it.firestoreValue == value } ?: AVAILABLE
    }
}

enum class CompanyVerificationStatus(val firestoreValue: String) {
    UNSUBMITTED("UNSUBMITTED"),
    PENDING("PENDING"),
    VERIFIED("VERIFIED"),
    REJECTED("REJECTED");

    companion object {
        fun fromFirestore(value: String?): CompanyVerificationStatus =
            entries.firstOrNull { it.firestoreValue == value } ?: UNSUBMITTED
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val uid: String = "",
    val fullName: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val accountType: String = AccountType.CUSTOMER.firestoreValue,
    val emailVerified: Boolean = false,
    val accountStatus: String = AccountStatus.PENDING_VERIFICATION.firestoreValue,
    val photoUrl: String = "",
    val companyName: String = "",
    val businessActivity: String = "",
    val businessAddress: String = "",
    val companyDocumentUrls: List<String> = emptyList(),
    val companyVerificationStatus: String = CompanyVerificationStatus.UNSUBMITTED.firestoreValue,
    val availabilityStatus: String = DriverAvailabilityStatus.AVAILABLE.firestoreValue,
    val completedOperationsCount: Int = 0,
    val rating: Double = 0.0,
    val ratingsCount: Int = 0,
    val currentLatitude: Double? = null,
    val currentLongitude: Double? = null,
    val currentLocationLabel: String = "",
    val locationSharingEnabled: Boolean = false,
    @ServerTimestamp val locationUpdatedAt: Timestamp? = null,
    val statusReason: String = "",
    val lastAdminActionBy: String = "",
    @ServerTimestamp val registrationDate: Timestamp? = null,
    @ServerTimestamp val acceptedTermsAt: Timestamp? = null,
    @ServerTimestamp val acceptedPrivacyAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedAccountType(): AccountType? = AccountType.fromFirestore(accountType)
    fun resolvedAccountStatus(): AccountStatus = AccountStatus.fromFirestore(accountStatus)
    fun resolvedAvailabilityStatus(): DriverAvailabilityStatus =
        DriverAvailabilityStatus.fromFirestore(availabilityStatus)
    fun resolvedCompanyVerificationStatus(): CompanyVerificationStatus =
        CompanyVerificationStatus.fromFirestore(companyVerificationStatus)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "uid" to uid,
        "fullName" to fullName,
        "email" to email,
        "phoneNumber" to phoneNumber,
        "accountType" to accountType,
        "emailVerified" to emailVerified,
        "accountStatus" to accountStatus,
        "registrationDate" to FieldValue.serverTimestamp(),
        "acceptedTermsAt" to FieldValue.serverTimestamp(),
        "acceptedPrivacyAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class AdminRecord(
    val uid: String = "",
    val email: String = "",
    val role: String = "",
    val fullName: String = "",
    val photoUrl: String = "",
    val status: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedRole(): AdminRole? = AdminRole.fromFirestore(role)
}

sealed interface AuthenticatedSession {
    val uid: String
    val email: String
    val emailVerified: Boolean

    data class StandardUser(
        override val uid: String,
        override val email: String,
        override val emailVerified: Boolean,
        val profile: UserProfile?
    ) : AuthenticatedSession

    data class ExecutiveAdmin(
        override val uid: String,
        override val email: String,
        override val emailVerified: Boolean,
        val role: AdminRole,
        val fullName: String,
        val photoUrl: String = ""
    ) : AuthenticatedSession
}
