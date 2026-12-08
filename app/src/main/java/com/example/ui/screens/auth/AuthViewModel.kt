package com.example.ui.screens.auth

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.core.model.AccountType
import com.example.core.model.AdminRole
import com.example.core.model.AuthenticatedSession
import com.example.core.preferences.UserPreferencesRepository
import com.example.core.validation.AuthValidator
import com.example.core.validation.ValidationError
import com.example.data.AuthFailureReason
import com.example.data.AuthRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginFormState(
    val email: String = "",
    val password: String = "",
    val rememberMe: Boolean = true,
    @StringRes val emailErrorRes: Int? = null,
    @StringRes val passwordErrorRes: Int? = null,
    @StringRes val submitErrorRes: Int? = null,
    val isLoading: Boolean = false
)

data class RegisterFormState(
    val fullName: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val selectedAccountType: AccountType? = null,
    val acceptedTerms: Boolean = false,
    val acceptedPrivacy: Boolean = false,
    @StringRes val fullNameErrorRes: Int? = null,
    @StringRes val emailErrorRes: Int? = null,
    @StringRes val phoneErrorRes: Int? = null,
    @StringRes val passwordErrorRes: Int? = null,
    @StringRes val confirmPasswordErrorRes: Int? = null,
    @StringRes val accountTypeErrorRes: Int? = null,
    @StringRes val termsErrorRes: Int? = null,
    @StringRes val privacyErrorRes: Int? = null,
    @StringRes val submitErrorRes: Int? = null,
    val isLoading: Boolean = false
)

data class ForgotPasswordFormState(
    val email: String = "",
    @StringRes val emailErrorRes: Int? = null,
    @StringRes val errorRes: Int? = null,
    val isSuccess: Boolean = false,
    val isLoading: Boolean = false
)

data class EmailVerificationUiState(
    val isLoading: Boolean = false,
    val resendCooldownSeconds: Int = 0,
    @StringRes val statusMessageRes: Int? = null,
    val isErrorStatus: Boolean = false
)

data class AdminLoginFormState(
    val selectedRole: AdminRole = AdminRole.CEO,
    val email: String = "",
    val password: String = "",
    @StringRes val emailErrorRes: Int? = null,
    @StringRes val passwordErrorRes: Int? = null,
    @StringRes val submitErrorRes: Int? = null,
    val isLoading: Boolean = false
)

class AuthViewModel(
    private val authRepository: AuthRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _loginState = MutableStateFlow(LoginFormState())
    val loginState: StateFlow<LoginFormState> = _loginState.asStateFlow()

    private val _registerState = MutableStateFlow(RegisterFormState())
    val registerState: StateFlow<RegisterFormState> = _registerState.asStateFlow()

    private val _forgotPasswordState = MutableStateFlow(ForgotPasswordFormState())
    val forgotPasswordState: StateFlow<ForgotPasswordFormState> = _forgotPasswordState.asStateFlow()

    private val _verificationState = MutableStateFlow(EmailVerificationUiState())
    val verificationState: StateFlow<EmailVerificationUiState> = _verificationState.asStateFlow()

    private val _adminLoginState = MutableStateFlow(AdminLoginFormState())
    val adminLoginState: StateFlow<AdminLoginFormState> = _adminLoginState.asStateFlow()

    private var cooldownJob: Job? = null
    private var prefilledFromPrefs = false

    fun applyRememberedPreferences(rememberMe: Boolean, rememberedEmail: String) {
        if (prefilledFromPrefs) return
        prefilledFromPrefs = true
        _loginState.update {
            it.copy(
                rememberMe = rememberMe,
                email = if (rememberMe && it.email.isBlank()) rememberedEmail else it.email
            )
        }
    }

    // --- Login Actions ---

    fun onLoginEmailChanged(value: String) {
        _loginState.update { it.copy(email = value, emailErrorRes = null, submitErrorRes = null) }
    }

    fun onLoginPasswordChanged(value: String) {
        _loginState.update { it.copy(password = value, passwordErrorRes = null, submitErrorRes = null) }
    }

    fun onRememberMeChanged(checked: Boolean) {
        _loginState.update { it.copy(rememberMe = checked) }
    }

    fun submitLogin(onSuccess: (AuthenticatedSession.StandardUser) -> Unit) {
        val current = _loginState.value
        val emailErr = AuthValidator.validateEmail(current.email)?.toStringRes()
        val passwordErr = AuthValidator.validateLoginPassword(current.password)?.toStringRes()

        if (emailErr != null || passwordErr != null) {
            _loginState.update {
                it.copy(emailErrorRes = emailErr, passwordErrorRes = passwordErr)
            }
            return
        }

        viewModelScope.launch {
            _loginState.update { it.copy(isLoading = true, submitErrorRes = null) }
            preferencesRepository.updateRememberMe(current.rememberMe, current.email)

            val result = authRepository.loginStandardUser(
                email = current.email,
                password = current.password
            )
            result.fold(
                onSuccess = { session ->
                    _loginState.update { it.copy(isLoading = false, password = "") }
                    onSuccess(session)
                },
                onFailure = { error ->
                    val reason = error as? AuthFailureReason
                        ?: AuthFailureReason.Unexpected(error.localizedMessage)
                    _loginState.update {
                        it.copy(isLoading = false, submitErrorRes = reason.toStringRes())
                    }
                }
            )
        }
    }

    // --- Registration Actions ---

    fun onRegisterFullNameChanged(value: String) {
        _registerState.update {
            it.copy(fullName = value, fullNameErrorRes = null, submitErrorRes = null)
        }
    }

    fun onRegisterEmailChanged(value: String) {
        _registerState.update {
            it.copy(email = value, emailErrorRes = null, submitErrorRes = null)
        }
    }

    fun onRegisterPhoneChanged(value: String) {
        _registerState.update {
            it.copy(phoneNumber = value, phoneErrorRes = null, submitErrorRes = null)
        }
    }

    fun onRegisterPasswordChanged(value: String) {
        _registerState.update {
            it.copy(password = value, passwordErrorRes = null, submitErrorRes = null)
        }
    }

    fun onRegisterConfirmPasswordChanged(value: String) {
        _registerState.update {
            it.copy(confirmPassword = value, confirmPasswordErrorRes = null, submitErrorRes = null)
        }
    }

    fun onRegisterAccountTypeSelected(accountType: AccountType) {
        _registerState.update {
            it.copy(selectedAccountType = accountType, accountTypeErrorRes = null, submitErrorRes = null)
        }
    }

    fun onRegisterTermsChecked(accepted: Boolean) {
        _registerState.update {
            it.copy(acceptedTerms = accepted, termsErrorRes = null, submitErrorRes = null)
        }
    }

    fun onRegisterPrivacyChecked(accepted: Boolean) {
        _registerState.update {
            it.copy(acceptedPrivacy = accepted, privacyErrorRes = null, submitErrorRes = null)
        }
    }

    fun submitRegistration(onRegistered: () -> Unit) {
        val s = _registerState.value
        val nameErr = AuthValidator.validateFullName(s.fullName)?.toStringRes()
        val emailErr = AuthValidator.validateEmail(s.email)?.toStringRes()
        val phoneErr = AuthValidator.validatePhoneNumber(s.phoneNumber)?.toStringRes()
        val passwordErr = AuthValidator.validatePassword(s.password)?.toStringRes()
        val confirmErr = AuthValidator.validateConfirmPassword(s.password, s.confirmPassword)?.toStringRes()
        val roleErr = AuthValidator.validateAccountType(s.selectedAccountType)?.toStringRes()
        val termsErr = if (!s.acceptedTerms) ValidationError.TERMS_REQUIRED.toStringRes() else null
        val privacyErr = if (!s.acceptedPrivacy) ValidationError.PRIVACY_REQUIRED.toStringRes() else null

        if (listOf(
                nameErr, emailErr, phoneErr, passwordErr, confirmErr, roleErr, termsErr, privacyErr
            ).any { it != null }
        ) {
            _registerState.update {
                it.copy(
                    fullNameErrorRes = nameErr,
                    emailErrorRes = emailErr,
                    phoneErrorRes = phoneErr,
                    passwordErrorRes = passwordErr,
                    confirmPasswordErrorRes = confirmErr,
                    accountTypeErrorRes = roleErr,
                    termsErrorRes = termsErr,
                    privacyErrorRes = privacyErr
                )
            }
            return
        }

        val role = requireNotNull(s.selectedAccountType)
        viewModelScope.launch {
            _registerState.update { it.copy(isLoading = true, submitErrorRes = null) }
            val result = authRepository.registerUser(
                fullName = s.fullName,
                email = s.email,
                phoneNumber = s.phoneNumber,
                password = s.password,
                accountType = role
            )
            result.fold(
                onSuccess = {
                    _registerState.update { RegisterFormState() }
                    startResendCooldown()
                    onRegistered()
                },
                onFailure = { error ->
                    val reason = error as? AuthFailureReason
                        ?: AuthFailureReason.Unexpected(error.localizedMessage)
                    _registerState.update {
                        it.copy(isLoading = false, submitErrorRes = reason.toStringRes())
                    }
                }
            )
        }
    }

    // --- Forgot Password Actions ---

    fun onForgotPasswordEmailChanged(value: String) {
        _forgotPasswordState.update {
            it.copy(email = value, emailErrorRes = null, errorRes = null, isSuccess = false)
        }
    }

    fun submitForgotPassword() {
        val current = _forgotPasswordState.value
        val emailErr = AuthValidator.validateEmail(current.email)?.toStringRes()
        if (emailErr != null) {
            _forgotPasswordState.update { it.copy(emailErrorRes = emailErr) }
            return
        }

        viewModelScope.launch {
            _forgotPasswordState.update {
                it.copy(isLoading = true, errorRes = null, isSuccess = false)
            }
            val result = authRepository.sendPasswordResetEmail(current.email)
            result.fold(
                onSuccess = {
                    _forgotPasswordState.update {
                        it.copy(isLoading = false, isSuccess = true)
                    }
                },
                onFailure = { error ->
                    val reason = error as? AuthFailureReason
                        ?: AuthFailureReason.Unexpected(error.localizedMessage)
                    _forgotPasswordState.update {
                        it.copy(isLoading = false, errorRes = reason.toStringRes())
                    }
                }
            )
        }
    }

    // --- Email Verification Actions ---

    fun checkVerificationStatus(onVerified: (String) -> Unit) {
        viewModelScope.launch {
            _verificationState.update {
                it.copy(isLoading = true, statusMessageRes = null, isErrorStatus = false)
            }
            val result = authRepository.refreshAndSyncEmailVerification()
            result.fold(
                onSuccess = { verified ->
                    if (verified) {
                        val uid = authRepository.currentUser?.uid.orEmpty()
                        _verificationState.update { it.copy(isLoading = false) }
                        onVerified(uid)
                    } else {
                        _verificationState.update {
                            it.copy(
                                isLoading = false,
                                statusMessageRes = R.string.verify_still_unverified,
                                isErrorStatus = true
                            )
                        }
                    }
                },
                onFailure = { error ->
                    val reason = error as? AuthFailureReason
                        ?: AuthFailureReason.Unexpected(error.localizedMessage)
                    _verificationState.update {
                        it.copy(
                            isLoading = false,
                            statusMessageRes = reason.toStringRes(),
                            isErrorStatus = true
                        )
                    }
                }
            )
        }
    }

    fun resendVerificationEmail() {
        if (_verificationState.value.resendCooldownSeconds > 0) return
        viewModelScope.launch {
            _verificationState.update {
                it.copy(isLoading = true, statusMessageRes = null, isErrorStatus = false)
            }
            val result = authRepository.resendVerificationEmail()
            result.fold(
                onSuccess = {
                    _verificationState.update {
                        it.copy(
                            isLoading = false,
                            statusMessageRes = R.string.verify_resend_sent,
                            isErrorStatus = false
                        )
                    }
                    startResendCooldown()
                },
                onFailure = { error ->
                    val reason = error as? AuthFailureReason
                        ?: AuthFailureReason.Unexpected(error.localizedMessage)
                    _verificationState.update {
                        it.copy(
                            isLoading = false,
                            statusMessageRes = reason.toStringRes(),
                            isErrorStatus = true
                        )
                    }
                }
            )
        }
    }

    private fun startResendCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (sec in 60 downTo 1) {
                _verificationState.update { it.copy(resendCooldownSeconds = sec) }
                delay(1000L)
            }
            _verificationState.update { it.copy(resendCooldownSeconds = 0) }
        }
    }

    // --- Hidden Executive Admin Login Actions ---

    fun onAdminRoleSelected(role: AdminRole) {
        _adminLoginState.update { it.copy(selectedRole = role, submitErrorRes = null) }
    }

    fun onAdminEmailChanged(value: String) {
        _adminLoginState.update { it.copy(email = value, emailErrorRes = null, submitErrorRes = null) }
    }

    fun onAdminPasswordChanged(value: String) {
        _adminLoginState.update {
            it.copy(password = value, passwordErrorRes = null, submitErrorRes = null)
        }
    }

    fun submitAdminLogin(onAdminAuthenticated: (AuthenticatedSession.ExecutiveAdmin) -> Unit) {
        val current = _adminLoginState.value
        val emailErr = AuthValidator.validateEmail(current.email)?.toStringRes()
        val passwordErr = AuthValidator.validateLoginPassword(current.password)?.toStringRes()
        if (emailErr != null || passwordErr != null) {
            _adminLoginState.update {
                it.copy(emailErrorRes = emailErr, passwordErrorRes = passwordErr)
            }
            return
        }

        viewModelScope.launch {
            _adminLoginState.update { it.copy(isLoading = true, submitErrorRes = null) }
            val result = authRepository.loginExecutiveAdmin(
                email = current.email,
                password = current.password,
                selectedRole = current.selectedRole
            )
            result.fold(
                onSuccess = { adminSession ->
                    _adminLoginState.update { it.copy(isLoading = false, password = "") }
                    onAdminAuthenticated(adminSession)
                },
                onFailure = { error ->
                    val reason = error as? AuthFailureReason
                        ?: AuthFailureReason.Unexpected(error.localizedMessage)
                    _adminLoginState.update {
                        it.copy(isLoading = false, submitErrorRes = reason.toStringRes())
                    }
                }
            )
        }
    }
}

class AuthViewModelFactory(
    private val authRepository: AuthRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AuthViewModel::class.java)) {
            return AuthViewModel(authRepository, preferencesRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
