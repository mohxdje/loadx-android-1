package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.preferences.UserPreferencesRepository
import com.example.data.AdminDashboardRepository
import com.example.data.AuthRepository
import com.example.data.CustomerRepository
import com.example.data.DriverRepository
import com.example.data.MerchantRepository
import com.example.notifications.LoadxNotificationManager
import com.example.ui.MainViewModel
import com.example.ui.MainViewModelFactory
import com.example.ui.navigation.LoadxNavHost
import com.example.ui.screens.auth.AuthViewModel
import com.example.ui.screens.auth.AuthViewModelFactory
import com.example.ui.theme.LoadxTheme

class MainActivity : ComponentActivity() {

    private val preferencesRepository by lazy {
        UserPreferencesRepository(applicationContext)
    }

    private val authRepository by lazy {
        AuthRepository(applicationContext)
    }

    private val adminDashboardRepository by lazy {
        AdminDashboardRepository(applicationContext)
    }

    private val driverRepository by lazy {
        DriverRepository(applicationContext)
    }

    private val merchantRepository by lazy {
        MerchantRepository(applicationContext)
    }

    private val customerRepository by lazy {
        CustomerRepository(applicationContext)
    }

    private val mainViewModel: MainViewModel by viewModels {
        MainViewModelFactory(
            preferencesRepository = preferencesRepository,
            authRepository = authRepository
        )
    }

    private val authViewModel: AuthViewModel by viewModels {
        AuthViewModelFactory(
            authRepository = authRepository,
            preferencesRepository = preferencesRepository
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        LoadxNotificationManager.ensureNotificationChannels(applicationContext)
        mainViewModel.onDeepLinkIntent(intent)
        setContent {
            val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
            LoadxTheme(
                themeMode = uiState.themeMode,
                language = uiState.language
            ) {
                LoadxNavHost(
                    uiState = uiState,
                    mainViewModel = mainViewModel,
                    authViewModel = authViewModel,
                    adminDashboardRepository = adminDashboardRepository,
                    driverRepository = driverRepository,
                    merchantRepository = merchantRepository,
                    customerRepository = customerRepository
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        mainViewModel.onDeepLinkIntent(intent)
    }
}
