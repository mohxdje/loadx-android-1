package com.example.ui.navigation

sealed class LoadxRoute(val route: String) {
    data object Splash : LoadxRoute("splash")
    data object Onboarding : LoadxRoute("onboarding")
    data object Login : LoadxRoute("login")
    data object Register : LoadxRoute("register")
    data object ForgotPassword : LoadxRoute("forgot_password")
    data object EmailVerification : LoadxRoute("email_verification")
    data object AdminLogin : LoadxRoute("admin_login")
    data object AdminDashboard : LoadxRoute("admin_dashboard")
    data object DriverDashboard : LoadxRoute("driver_dashboard")
    data object MerchantDashboard : LoadxRoute("merchant_dashboard")
    data object CustomerDashboard : LoadxRoute("customer_dashboard")
    data object AuthenticatedHome : LoadxRoute("authenticated_home")
    data object Preferences : LoadxRoute("preferences")
}
