package com.example.core.validation

import com.example.core.model.AccountType

enum class ValidationError {
    FULL_NAME_REQUIRED,
    FULL_NAME_TOO_SHORT,
    FULL_NAME_TOO_LONG,
    EMAIL_REQUIRED,
    EMAIL_INVALID,
    PHONE_REQUIRED,
    PHONE_INVALID,
    PASSWORD_REQUIRED,
    PASSWORD_TOO_SHORT,
    PASSWORD_WEAK,
    CONFIRM_PASSWORD_MISMATCH,
    ACCOUNT_TYPE_REQUIRED,
    TERMS_REQUIRED,
    PRIVACY_REQUIRED
}

object AuthValidator {

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val PHONE_ALLOWED_REGEX = Regex("^\\+?[0-9\\s\\-()]{6,25}$")

    fun normalizeEmail(email: String): String = email.trim().lowercase()

    fun normalizePhone(phone: String): String = phone.trim()

    fun validateFullName(raw: String): ValidationError? {
        val trimmed = raw.trim()
        return when {
            trimmed.isEmpty() -> ValidationError.FULL_NAME_REQUIRED
            trimmed.length < 2 -> ValidationError.FULL_NAME_TOO_SHORT
            trimmed.length > 100 -> ValidationError.FULL_NAME_TOO_LONG
            else -> null
        }
    }

    fun validateEmail(raw: String): ValidationError? {
        val normalized = normalizeEmail(raw)
        return when {
            normalized.isEmpty() -> ValidationError.EMAIL_REQUIRED
            normalized.length !in 5..254 || !EMAIL_REGEX.matches(normalized) -> ValidationError.EMAIL_INVALID
            else -> null
        }
    }

    fun validatePhoneNumber(raw: String): ValidationError? {
        val trimmed = normalizePhone(raw)
        val digitsCount = trimmed.count { it.isDigit() }
        return when {
            trimmed.isEmpty() -> ValidationError.PHONE_REQUIRED
            !PHONE_ALLOWED_REGEX.matches(trimmed) || digitsCount < 8 || trimmed.length > 25 ->
                ValidationError.PHONE_INVALID
            else -> null
        }
    }

    fun validatePassword(raw: String): ValidationError? {
        return when {
            raw.isEmpty() -> ValidationError.PASSWORD_REQUIRED
            raw.length < 8 -> ValidationError.PASSWORD_TOO_SHORT
            !raw.any { it.isLetter() } || !raw.any { it.isDigit() } -> ValidationError.PASSWORD_WEAK
            else -> null
        }
    }

    fun validateLoginPassword(raw: String): ValidationError? {
        return if (raw.isEmpty()) ValidationError.PASSWORD_REQUIRED else null
    }

    fun validateConfirmPassword(password: String, confirmPassword: String): ValidationError? {
        return if (password != confirmPassword) ValidationError.CONFIRM_PASSWORD_MISMATCH else null
    }

    fun validateAccountType(accountType: AccountType?): ValidationError? {
        return if (accountType == null) ValidationError.ACCOUNT_TYPE_REQUIRED else null
    }
}
