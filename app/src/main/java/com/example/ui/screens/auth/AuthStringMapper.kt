package com.example.ui.screens.auth

import androidx.annotation.StringRes
import com.example.R
import com.example.core.model.AccountStatus
import com.example.core.model.AccountType
import com.example.core.validation.ValidationError
import com.example.data.AuthFailureReason

@StringRes
fun ValidationError.toStringRes(): Int = when (this) {
    ValidationError.FULL_NAME_REQUIRED -> R.string.err_full_name_required
    ValidationError.FULL_NAME_TOO_SHORT -> R.string.err_full_name_short
    ValidationError.FULL_NAME_TOO_LONG -> R.string.err_full_name_long
    ValidationError.EMAIL_REQUIRED -> R.string.err_email_required
    ValidationError.EMAIL_INVALID -> R.string.err_email_invalid
    ValidationError.PHONE_REQUIRED -> R.string.err_phone_required
    ValidationError.PHONE_INVALID -> R.string.err_phone_invalid
    ValidationError.PASSWORD_REQUIRED -> R.string.err_password_required
    ValidationError.PASSWORD_TOO_SHORT -> R.string.err_password_short
    ValidationError.PASSWORD_WEAK -> R.string.err_password_weak
    ValidationError.CONFIRM_PASSWORD_MISMATCH -> R.string.err_confirm_mismatch
    ValidationError.ACCOUNT_TYPE_REQUIRED -> R.string.err_account_type_required
    ValidationError.TERMS_REQUIRED -> R.string.err_terms_required
    ValidationError.PRIVACY_REQUIRED -> R.string.err_privacy_required
}

@StringRes
fun AuthFailureReason.toStringRes(): Int = when (this) {
    AuthFailureReason.InvalidCredentials -> R.string.auth_err_invalid_credentials
    AuthFailureReason.UserNotFound -> R.string.auth_err_user_not_found
    AuthFailureReason.EmailAlreadyInUse -> R.string.auth_err_email_in_use
    AuthFailureReason.WeakPassword -> R.string.auth_err_weak_password
    AuthFailureReason.NetworkError -> R.string.auth_err_network
    AuthFailureReason.TooManyRequests -> R.string.auth_err_too_many_requests
    AuthFailureReason.AccountSuspended -> R.string.auth_err_suspended
    AuthFailureReason.AccountBanned -> R.string.auth_err_banned
    AuthFailureReason.AdminEmailNotVerified -> R.string.auth_err_admin_unverified
    AuthFailureReason.AdminUnauthorized -> R.string.auth_err_admin_unauthorized
    AuthFailureReason.AdminRoleMismatch -> R.string.auth_err_admin_role_mismatch
    AuthFailureReason.EmailPasswordProviderDisabled -> R.string.auth_err_provider_disabled
    AuthFailureReason.SessionMissing,
    is AuthFailureReason.Unexpected -> R.string.auth_err_unexpected
}

@StringRes
fun AccountType.labelStringRes(): Int = when (this) {
    AccountType.DRIVER -> R.string.role_driver
    AccountType.MERCHANT -> R.string.role_merchant
    AccountType.CUSTOMER -> R.string.role_customer
}

@StringRes
fun AccountStatus.labelStringRes(): Int = when (this) {
    AccountStatus.ACTIVE -> R.string.status_active
    AccountStatus.PENDING_VERIFICATION -> R.string.status_pending
    AccountStatus.SUSPENDED -> R.string.status_suspended
    AccountStatus.BANNED -> R.string.status_banned
}
