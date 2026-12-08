package com.example.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.model.AccountStatus
import com.example.core.model.AccountType
import com.example.core.model.AuthenticatedSession
import com.example.data.AdminDashboardRepository
import com.example.data.CustomerRepository
import com.example.data.DriverRepository
import com.example.data.MerchantRepository
import com.example.ui.AuthSessionState
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.screens.admin.AdminDashboardShell
import com.example.ui.screens.admin.AdminDashboardViewModel
import com.example.ui.screens.admin.AdminDashboardViewModelFactory
import com.example.ui.screens.auth.AdminLoginScreen
import com.example.ui.screens.auth.AuthViewModel
import com.example.ui.screens.auth.EmailVerificationScreen
import com.example.ui.screens.auth.ForgotPasswordScreen
import com.example.ui.screens.auth.LoginScreen
import com.example.ui.screens.auth.RegisterScreen
import com.example.ui.screens.customer.CustomerDashboardShell
import com.example.ui.screens.customer.CustomerDashboardViewModel
import com.example.ui.screens.customer.CustomerDashboardViewModelFactory
import com.example.ui.screens.driver.DriverDashboardShell
import com.example.ui.screens.driver.DriverDashboardViewModel
import com.example.ui.screens.driver.DriverDashboardViewModelFactory
import com.example.ui.screens.hub.AuthenticatedHomeScreen
import com.example.ui.screens.merchant.MerchantDashboardShell
import com.example.ui.screens.merchant.MerchantDashboardViewModel
import com.example.ui.screens.merchant.MerchantDashboardViewModelFactory
import com.example.ui.screens.onboarding.OnboardingScreen
import com.example.ui.screens.preferences.PreferencesScreen
import com.example.ui.screens.splash.SplashScreen

private fun AuthenticatedSession.isActiveDriverSession(): Boolean {
    val std = this as? AuthenticatedSession.StandardUser ?: return false
    val profile = std.profile ?: return false
    return std.emailVerified &&
        profile.resolvedAccountType() == AccountType.DRIVER &&
        profile.resolvedAccountStatus() == AccountStatus.ACTIVE
}

private fun AuthenticatedSession.isActiveMerchantSession(): Boolean {
    val std = this as? AuthenticatedSession.StandardUser ?: return false
    val profile = std.profile ?: return false
    return std.emailVerified &&
        profile.resolvedAccountType() == AccountType.MERCHANT &&
        profile.resolvedAccountStatus() == AccountStatus.ACTIVE
}

private fun AuthenticatedSession.isActiveCustomerSession(): Boolean {
    val std = this as? AuthenticatedSession.StandardUser ?: return false
    val profile = std.profile ?: return false
    return std.emailVerified &&
        profile.resolvedAccountType() == AccountType.CUSTOMER &&
        profile.resolvedAccountStatus() == AccountStatus.ACTIVE
}

private fun AuthenticatedSession.resolvedHomeRoute(): String {
    if (!emailVerified) return LoadxRoute.EmailVerification.route
    return when (this) {
        is AuthenticatedSession.ExecutiveAdmin -> LoadxRoute.AdminDashboard.route
        is AuthenticatedSession.StandardUser -> {
            when {
                isActiveDriverSession() -> LoadxRoute.DriverDashboard.route
                isActiveMerchantSession() -> LoadxRoute.MerchantDashboard.route
                isActiveCustomerSession() -> LoadxRoute.CustomerDashboard.route
                else -> LoadxRoute.AuthenticatedHome.route
            }
        }
    }
}

@Composable
fun LoadxNavHost(
    uiState: MainUiState,
    mainViewModel: MainViewModel,
    authViewModel: AuthViewModel,
    adminDashboardRepository: AdminDashboardRepository,
    driverRepository: DriverRepository,
    merchantRepository: MerchantRepository,
    customerRepository: CustomerRepository,
    navController: NavHostController = rememberNavController()
) {
    val loginState by authViewModel.loginState.collectAsStateWithLifecycle()
    val registerState by authViewModel.registerState.collectAsStateWithLifecycle()
    val forgotPasswordState by authViewModel.forgotPasswordState.collectAsStateWithLifecycle()
    val verificationState by authViewModel.verificationState.collectAsStateWithLifecycle()
    val adminLoginState by authViewModel.adminLoginState.collectAsStateWithLifecycle()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val pendingDeepLink by mainViewModel.pendingDeepLink.collectAsStateWithLifecycle()

    // Pre-fill Login email from DataStore Remember Me once preferences load
    LaunchedEffect(uiState.isPreferencesLoaded, uiState.rememberMe, uiState.rememberedEmail) {
        if (uiState.isPreferencesLoaded) {
            authViewModel.applyRememberedPreferences(
                rememberMe = uiState.rememberMe,
                rememberedEmail = uiState.rememberedEmail
            )
        }
    }

    // Reactive auth session safety gate: enforce role & verification boundaries across all dashboards
    LaunchedEffect(uiState.sessionState, currentRoute) {
        val protectedRoutes = setOf(
            LoadxRoute.AuthenticatedHome.route,
            LoadxRoute.EmailVerification.route,
            LoadxRoute.AdminDashboard.route,
            LoadxRoute.DriverDashboard.route,
            LoadxRoute.MerchantDashboard.route,
            LoadxRoute.CustomerDashboard.route
        )
        when (val session = uiState.sessionState) {
            AuthSessionState.Unauthenticated -> {
                if (currentRoute in protectedRoutes) {
                    navController.navigate(LoadxRoute.Login.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
            is AuthSessionState.PendingVerification -> {
                if (currentRoute == LoadxRoute.AdminDashboard.route ||
                    currentRoute == LoadxRoute.DriverDashboard.route ||
                    currentRoute == LoadxRoute.MerchantDashboard.route ||
                    currentRoute == LoadxRoute.CustomerDashboard.route ||
                    currentRoute == LoadxRoute.AuthenticatedHome.route
                ) {
                    navController.navigate(LoadxRoute.EmailVerification.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
            is AuthSessionState.Authenticated -> {
                val authSession = session.session
                val isAdmin = authSession is AuthenticatedSession.ExecutiveAdmin
                val isActiveDriver = authSession.isActiveDriverSession()
                val isActiveMerchant = authSession.isActiveMerchantSession()
                val isActiveCustomer = authSession.isActiveCustomerSession()

                when (currentRoute) {
                    LoadxRoute.AdminDashboard.route -> {
                        if (!isAdmin) {
                            navController.navigate(authSession.resolvedHomeRoute()) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                    LoadxRoute.DriverDashboard.route -> {
                        if (!isActiveDriver) {
                            navController.navigate(authSession.resolvedHomeRoute()) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                    LoadxRoute.MerchantDashboard.route -> {
                        if (!isActiveMerchant) {
                            navController.navigate(authSession.resolvedHomeRoute()) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                    LoadxRoute.CustomerDashboard.route -> {
                        if (!isActiveCustomer) {
                            navController.navigate(authSession.resolvedHomeRoute()) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                    LoadxRoute.AuthenticatedHome.route -> {
                        if (isAdmin || isActiveDriver || isActiveMerchant || isActiveCustomer) {
                            navController.navigate(authSession.resolvedHomeRoute()) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                }
            }
            AuthSessionState.Loading -> Unit
        }
    }

    NavHost(
        navController = navController,
        startDestination = LoadxRoute.Splash.route,
        enterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(280)
            ) + fadeIn(animationSpec = tween(280))
        },
        exitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(240)
            ) + fadeOut(animationSpec = tween(240))
        },
        popEnterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(280)
            ) + fadeIn(animationSpec = tween(280))
        },
        popExitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(240)
            ) + fadeOut(animationSpec = tween(240))
        }
    ) {
        composable(
            route = LoadxRoute.Splash.route,
            enterTransition = { fadeIn(tween(200)) },
            exitTransition = { fadeOut(tween(260)) }
        ) {
            SplashScreen(
                isPreferencesLoaded = uiState.isPreferencesLoaded,
                onboardingCompleted = uiState.onboardingCompleted,
                sessionState = uiState.sessionState,
                onNavigateToOnboarding = {
                    navController.navigate(LoadxRoute.Onboarding.route) {
                        popUpTo(LoadxRoute.Splash.route) { inclusive = true }
                    }
                },
                onNavigateToLogin = {
                    navController.navigate(LoadxRoute.Login.route) {
                        popUpTo(LoadxRoute.Splash.route) { inclusive = true }
                    }
                },
                onNavigateToVerification = {
                    navController.navigate(LoadxRoute.EmailVerification.route) {
                        popUpTo(LoadxRoute.Splash.route) { inclusive = true }
                    }
                },
                onNavigateToAuthenticatedHome = {
                    navController.navigate(LoadxRoute.AuthenticatedHome.route) {
                        popUpTo(LoadxRoute.Splash.route) { inclusive = true }
                    }
                },
                onNavigateToDriverDashboard = {
                    navController.navigate(LoadxRoute.DriverDashboard.route) {
                        popUpTo(LoadxRoute.Splash.route) { inclusive = true }
                    }
                },
                onNavigateToMerchantDashboard = {
                    navController.navigate(LoadxRoute.MerchantDashboard.route) {
                        popUpTo(LoadxRoute.Splash.route) { inclusive = true }
                    }
                },
                onNavigateToCustomerDashboard = {
                    navController.navigate(LoadxRoute.CustomerDashboard.route) {
                        popUpTo(LoadxRoute.Splash.route) { inclusive = true }
                    }
                },
                onNavigateToAdminDashboard = {
                    navController.navigate(LoadxRoute.AdminDashboard.route) {
                        popUpTo(LoadxRoute.Splash.route) { inclusive = true }
                    }
                }
            )
        }

        composable(route = LoadxRoute.Onboarding.route) {
            OnboardingScreen(
                currentLanguage = uiState.language,
                onToggleLanguage = mainViewModel::setLanguage,
                onFinishOnboarding = {
                    mainViewModel.completeOnboarding()
                    val destination = when (val s = uiState.sessionState) {
                        is AuthSessionState.Authenticated -> s.session.resolvedHomeRoute()
                        is AuthSessionState.PendingVerification -> LoadxRoute.EmailVerification.route
                        else -> LoadxRoute.Login.route
                    }
                    navController.navigate(destination) {
                        popUpTo(LoadxRoute.Onboarding.route) { inclusive = true }
                    }
                }
            )
        }

        composable(route = LoadxRoute.Login.route) {
            LoginScreen(
                state = loginState,
                currentLanguage = uiState.language,
                onToggleLanguage = mainViewModel::setLanguage,
                onEmailChanged = authViewModel::onLoginEmailChanged,
                onPasswordChanged = authViewModel::onLoginPasswordChanged,
                onRememberMeChanged = authViewModel::onRememberMeChanged,
                onLoginSubmit = {
                    authViewModel.submitLogin { session ->
                        val nextRoute = session.resolvedHomeRoute()
                        navController.navigate(nextRoute) {
                            popUpTo(LoadxRoute.Login.route) { inclusive = true }
                        }
                    }
                },
                onNavigateToRegister = {
                    navController.navigate(LoadxRoute.Register.route)
                },
                onNavigateToForgotPassword = {
                    navController.navigate(LoadxRoute.ForgotPassword.route)
                },
                onOpenPreferences = {
                    navController.navigate(LoadxRoute.Preferences.route)
                },
                onOpenHiddenAdminLogin = {
                    navController.navigate(LoadxRoute.AdminLogin.route)
                }
            )
        }

        composable(route = LoadxRoute.Register.route) {
            RegisterScreen(
                state = registerState,
                onFullNameChanged = authViewModel::onRegisterFullNameChanged,
                onEmailChanged = authViewModel::onRegisterEmailChanged,
                onPhoneChanged = authViewModel::onRegisterPhoneChanged,
                onPasswordChanged = authViewModel::onRegisterPasswordChanged,
                onConfirmPasswordChanged = authViewModel::onRegisterConfirmPasswordChanged,
                onAccountTypeSelected = authViewModel::onRegisterAccountTypeSelected,
                onTermsChecked = authViewModel::onRegisterTermsChecked,
                onPrivacyChecked = authViewModel::onRegisterPrivacyChecked,
                onSubmitRegistration = {
                    authViewModel.submitRegistration {
                        navController.navigate(LoadxRoute.EmailVerification.route) {
                            popUpTo(LoadxRoute.Login.route) { inclusive = true }
                        }
                    }
                },
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(route = LoadxRoute.ForgotPassword.route) {
            ForgotPasswordScreen(
                state = forgotPasswordState,
                onEmailChanged = authViewModel::onForgotPasswordEmailChanged,
                onSubmitReset = authViewModel::submitForgotPassword,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(route = LoadxRoute.EmailVerification.route) {
            val pendingEmail = (uiState.sessionState as? AuthSessionState.PendingVerification)?.email
                .orEmpty()
            EmailVerificationScreen(
                email = pendingEmail,
                state = verificationState,
                onCheckVerification = {
                    authViewModel.checkVerificationStatus { verifiedUid ->
                        mainViewModel.onEmailVerifiedConfirmed(verifiedUid)
                        navController.navigate(LoadxRoute.AuthenticatedHome.route) {
                            popUpTo(LoadxRoute.EmailVerification.route) { inclusive = true }
                        }
                    }
                },
                onResendEmail = authViewModel::resendVerificationEmail,
                onSignOut = {
                    mainViewModel.signOut()
                }
            )
        }

        composable(route = LoadxRoute.AdminLogin.route) {
            AdminLoginScreen(
                state = adminLoginState,
                onRoleSelected = authViewModel::onAdminRoleSelected,
                onEmailChanged = authViewModel::onAdminEmailChanged,
                onPasswordChanged = authViewModel::onAdminPasswordChanged,
                onSubmitAdminLogin = {
                    authViewModel.submitAdminLogin { adminSession ->
                        mainViewModel.onExecutiveAdminAuthenticated(adminSession)
                        navController.navigate(LoadxRoute.AdminDashboard.route) {
                            popUpTo(LoadxRoute.Login.route) { inclusive = true }
                        }
                    }
                },
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(route = LoadxRoute.AdminDashboard.route) {
            val adminSession = (uiState.sessionState as? AuthSessionState.Authenticated)
                ?.session as? AuthenticatedSession.ExecutiveAdmin
            if (adminSession != null) {
                key(adminSession.uid) {
                    val adminViewModel: AdminDashboardViewModel = viewModel(
                        key = "admin_${adminSession.uid}",
                        factory = AdminDashboardViewModelFactory(
                            adminSession = adminSession,
                            repository = adminDashboardRepository
                        )
                    )
                    AdminDashboardShell(
                        adminSession = adminSession,
                        viewModel = adminViewModel,
                        themeMode = uiState.themeMode,
                        language = uiState.language,
                        onSelectTheme = mainViewModel::setThemeMode,
                        onSelectLanguage = mainViewModel::setLanguage,
                        onSignOut = {
                            mainViewModel.signOut()
                        }
                    )
                }
            }
        }

        composable(route = LoadxRoute.DriverDashboard.route) {
            val driverSession = (uiState.sessionState as? AuthSessionState.Authenticated)
                ?.session as? AuthenticatedSession.StandardUser
            if (driverSession != null && driverSession.isActiveDriverSession()) {
                val appContext = LocalContext.current.applicationContext
                key(driverSession.uid) {
                    val driverViewModel: DriverDashboardViewModel = viewModel(
                        key = "driver_${driverSession.uid}",
                        factory = DriverDashboardViewModelFactory(
                            session = driverSession,
                            repository = driverRepository,
                            appContext = appContext
                        )
                    )
                    DriverDashboardShell(
                        session = driverSession,
                        viewModel = driverViewModel,
                        themeMode = uiState.themeMode,
                        language = uiState.language,
                        pendingDeepLink = pendingDeepLink,
                        onConsumeDeepLink = mainViewModel::consumePendingDeepLink,
                        onSelectTheme = mainViewModel::setThemeMode,
                        onSelectLanguage = mainViewModel::setLanguage,
                        onSignOut = {
                            mainViewModel.signOut()
                        }
                    )
                }
            }
        }

        composable(route = LoadxRoute.MerchantDashboard.route) {
            val merchantSession = (uiState.sessionState as? AuthSessionState.Authenticated)
                ?.session as? AuthenticatedSession.StandardUser
            if (merchantSession != null && merchantSession.isActiveMerchantSession()) {
                val appContext = LocalContext.current.applicationContext
                key(merchantSession.uid) {
                    val merchantViewModel: MerchantDashboardViewModel = viewModel(
                        key = "merchant_${merchantSession.uid}",
                        factory = MerchantDashboardViewModelFactory(
                            session = merchantSession,
                            repository = merchantRepository,
                            appContext = appContext
                        )
                    )
                    MerchantDashboardShell(
                        session = merchantSession,
                        viewModel = merchantViewModel,
                        themeMode = uiState.themeMode,
                        language = uiState.language,
                        pendingDeepLink = pendingDeepLink,
                        onConsumeDeepLink = mainViewModel::consumePendingDeepLink,
                        onSelectTheme = mainViewModel::setThemeMode,
                        onSelectLanguage = mainViewModel::setLanguage,
                        onSignOut = {
                            mainViewModel.signOut()
                        }
                    )
                }
            }
        }

        composable(route = LoadxRoute.CustomerDashboard.route) {
            val customerSession = (uiState.sessionState as? AuthSessionState.Authenticated)
                ?.session as? AuthenticatedSession.StandardUser
            if (customerSession != null && customerSession.isActiveCustomerSession()) {
                val appContext = LocalContext.current.applicationContext
                key(customerSession.uid) {
                    val customerViewModel: CustomerDashboardViewModel = viewModel(
                        key = "customer_${customerSession.uid}",
                        factory = CustomerDashboardViewModelFactory(
                            session = customerSession,
                            repository = customerRepository,
                            appContext = appContext
                        )
                    )
                    CustomerDashboardShell(
                        session = customerSession,
                        viewModel = customerViewModel,
                        themeMode = uiState.themeMode,
                        language = uiState.language,
                        notifyOffers = uiState.notifyOffers,
                        notifyShipments = uiState.notifyShipments,
                        notifyMessages = uiState.notifyMessages,
                        pendingDeepLink = pendingDeepLink,
                        onConsumeDeepLink = mainViewModel::consumePendingDeepLink,
                        onSelectTheme = mainViewModel::setThemeMode,
                        onSelectLanguage = mainViewModel::setLanguage,
                        onUpdateNotificationPrefs = mainViewModel::setNotificationPreferences,
                        onSignOut = {
                            mainViewModel.signOut()
                        }
                    )
                }
            }
        }

        composable(route = LoadxRoute.AuthenticatedHome.route) {
            val authenticated = (uiState.sessionState as? AuthSessionState.Authenticated)?.session
            if (authenticated != null &&
                authenticated !is AuthenticatedSession.ExecutiveAdmin &&
                !authenticated.isActiveDriverSession() &&
                !authenticated.isActiveMerchantSession() &&
                !authenticated.isActiveCustomerSession()
            ) {
                key(authenticated.uid) {
                    AuthenticatedHomeScreen(
                        session = authenticated,
                        themeMode = uiState.themeMode,
                        language = uiState.language,
                        onSelectTheme = mainViewModel::setThemeMode,
                        onSelectLanguage = mainViewModel::setLanguage,
                        onOpenPreferences = {
                            navController.navigate(LoadxRoute.Preferences.route)
                        },
                        onReplayOnboarding = {
                            mainViewModel.replayOnboarding()
                            navController.navigate(LoadxRoute.Onboarding.route) {
                                popUpTo(LoadxRoute.AuthenticatedHome.route) { inclusive = true }
                            }
                        },
                        onSignOut = {
                            mainViewModel.signOut()
                        }
                    )
                }
            }
        }

        composable(route = LoadxRoute.Preferences.route) {
            PreferencesScreen(
                themeMode = uiState.themeMode,
                language = uiState.language,
                onSelectTheme = mainViewModel::setThemeMode,
                onSelectLanguage = mainViewModel::setLanguage,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }
    }
}
