package com.example.ui

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.model.AccountStatus
import com.example.core.model.AppLanguage
import com.example.core.model.AuthenticatedSession
import com.example.core.model.NotificationDeepLink
import com.example.core.model.ThemeMode
import com.example.core.preferences.UserPreferencesRepository
import com.example.data.AuthRepository
import com.example.notifications.LoadxNotificationManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AuthSessionState {
    data object Loading : AuthSessionState
    data object Unauthenticated : AuthSessionState
    data class PendingVerification(val uid: String, val email: String) : AuthSessionState
    data class Authenticated(val session: AuthenticatedSession) : AuthSessionState
}

data class MainUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.ARABIC,
    val onboardingCompleted: Boolean = false,
    val rememberMe: Boolean = true,
    val rememberedEmail: String = "",
    val notifyOffers: Boolean = true,
    val notifyShipments: Boolean = true,
    val notifyMessages: Boolean = true,
    val isPreferencesLoaded: Boolean = false,
    val sessionState: AuthSessionState = AuthSessionState.Loading
)

class MainViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _pendingDeepLink = MutableStateFlow<NotificationDeepLink?>(null)
    val pendingDeepLink: StateFlow<NotificationDeepLink?> = _pendingDeepLink.asStateFlow()

    private var activeAdminSession: AuthenticatedSession.ExecutiveAdmin? = null
    private var coldStartHandled = false
    private var lastTokenSyncedKey: String? = null

    init {
        viewModelScope.launch {
            val initialPrefs = preferencesRepository.userPreferencesFlow.first()
            if (!coldStartHandled) {
                coldStartHandled = true
                if (!initialPrefs.rememberMe && authRepository.currentUser != null) {
                    authRepository.signOut()
                }
            }

            preferencesRepository.userPreferencesFlow.collect { prefs ->
                _uiState.update {
                    it.copy(
                        themeMode = prefs.themeMode,
                        language = prefs.language,
                        onboardingCompleted = prefs.onboardingCompleted,
                        rememberMe = prefs.rememberMe,
                        rememberedEmail = prefs.rememberedEmail,
                        notifyOffers = prefs.notifyOffers,
                        notifyShipments = prefs.notifyShipments,
                        notifyMessages = prefs.notifyMessages,
                        isPreferencesLoaded = true
                    )
                }
                val currentSession = (_uiState.value.sessionState as? AuthSessionState.Authenticated)?.session
                if (currentSession is AuthenticatedSession.StandardUser &&
                    currentSession.emailVerified &&
                    currentSession.profile?.resolvedAccountStatus() == AccountStatus.ACTIVE
                ) {
                    syncTokenIfNeeded(currentSession.uid, prefs.language.code)
                }
            }
        }

        viewModelScope.launch {
            authRepository.authStateFlow.collectLatest { user ->
                if (user == null) {
                    activeAdminSession = null
                    lastTokenSyncedKey = null
                    _uiState.update { it.copy(sessionState = AuthSessionState.Unauthenticated) }
                    return@collectLatest
                }

                // Check if current session was explicitly authenticated as an Executive Admin
                val adminSession = activeAdminSession?.takeIf { it.uid == user.uid }
                if (adminSession != null) {
                    _uiState.update { it.copy(sessionState = AuthSessionState.Authenticated(adminSession)) }
                    return@collectLatest
                }

                // Gate unverified standard users cleanly; never treat unverified emails as verified
                if (!user.isEmailVerified) {
                    _uiState.update {
                        it.copy(
                            sessionState = AuthSessionState.PendingVerification(
                                uid = user.uid,
                                email = user.email.orEmpty()
                            )
                        )
                    }
                    return@collectLatest
                }

                // Verified user: observe Firestore profile, or check backend /admins/{uid} on cold restart
                authRepository.observeUserProfile(user.uid).collectLatest { profile ->
                    if (profile != null) {
                        val synced = if (!profile.emailVerified) {
                            authRepository.fetchOrSyncUserProfile(user) ?: profile
                        } else {
                            profile
                        }
                        val status = synced.resolvedAccountStatus()
                        if (status == AccountStatus.BANNED || status == AccountStatus.SUSPENDED) {
                            authRepository.signOut()
                            return@collectLatest
                        }
                        if (status == AccountStatus.ACTIVE && user.isEmailVerified) {
                            syncTokenIfNeeded(user.uid, _uiState.value.language.code)
                        }
                        _uiState.update {
                            it.copy(
                                sessionState = AuthSessionState.Authenticated(
                                    AuthenticatedSession.StandardUser(
                                        uid = user.uid,
                                        email = user.email ?: synced.email,
                                        emailVerified = user.isEmailVerified,
                                        profile = synced
                                    )
                                )
                            )
                        }
                    } else {
                        val verifiedAdmin = authRepository.verifyActiveExecutiveSession(user.uid)
                        if (verifiedAdmin != null) {
                            activeAdminSession = verifiedAdmin
                            _uiState.update {
                                it.copy(sessionState = AuthSessionState.Authenticated(verifiedAdmin))
                            }
                        } else {
                            _uiState.update {
                                it.copy(
                                    sessionState = AuthSessionState.Authenticated(
                                        AuthenticatedSession.StandardUser(
                                            uid = user.uid,
                                            email = user.email.orEmpty(),
                                            emailVerified = user.isEmailVerified,
                                            profile = null
                                        )
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun syncTokenIfNeeded(uid: String, languageCode: String) {
        val key = "$uid:$languageCode"
        if (lastTokenSyncedKey == key) return
        lastTokenSyncedKey = key
        viewModelScope.launch {
            authRepository.syncFcmToken(uid, languageCode)
        }
    }

    fun onDeepLinkIntent(intent: Intent?) {
        val parsed = LoadxNotificationManager.parseDeepLinkFromIntent(intent) ?: return
        _pendingDeepLink.value = parsed
        LoadxNotificationManager.clearDeepLinkExtras(intent)
    }

    fun consumePendingDeepLink() {
        _pendingDeepLink.value = null
    }

    fun onExecutiveAdminAuthenticated(session: AuthenticatedSession.ExecutiveAdmin) {
        activeAdminSession = session
        _uiState.update { it.copy(sessionState = AuthSessionState.Authenticated(session)) }
    }

    fun onEmailVerifiedConfirmed(uid: String) {
        viewModelScope.launch {
            val user = authRepository.currentUser ?: return@launch
            if (user.uid == uid && user.isEmailVerified) {
                val profile = authRepository.fetchOrSyncUserProfile(user)
                if (profile?.resolvedAccountStatus() == AccountStatus.ACTIVE) {
                    syncTokenIfNeeded(user.uid, _uiState.value.language.code)
                }
                _uiState.update {
                    it.copy(
                        sessionState = AuthSessionState.Authenticated(
                            AuthenticatedSession.StandardUser(
                                uid = user.uid,
                                email = user.email.orEmpty(),
                                emailVerified = true,
                                profile = profile
                            )
                        )
                    )
                }
            }
        }
    }

    fun setThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(themeMode)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setLanguage(language)
        }
    }

    fun setNotificationPreferences(
        notifyOffers: Boolean,
        notifyShipments: Boolean,
        notifyMessages: Boolean
    ) {
        viewModelScope.launch {
            preferencesRepository.setNotificationPreferences(
                notifyOffers = notifyOffers,
                notifyShipments = notifyShipments,
                notifyMessages = notifyMessages
            )
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            preferencesRepository.setOnboardingCompleted(true)
        }
    }

    fun replayOnboarding() {
        viewModelScope.launch {
            preferencesRepository.setOnboardingCompleted(false)
        }
    }

    fun signOut() {
        viewModelScope.launch {
            activeAdminSession = null
            lastTokenSyncedKey = null
            authRepository.signOut()
        }
    }
}

class MainViewModelFactory(
    private val preferencesRepository: UserPreferencesRepository,
    private val authRepository: AuthRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            return MainViewModel(preferencesRepository, authRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
