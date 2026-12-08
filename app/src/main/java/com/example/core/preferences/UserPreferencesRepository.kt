package com.example.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AppLanguage
import com.example.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.loadxDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "loadx_user_preferences"
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.ARABIC,
    val onboardingCompleted: Boolean = false,
    val rememberMe: Boolean = true,
    val rememberedEmail: String = "",
    val notifyOffers: Boolean = true,
    val notifyShipments: Boolean = true,
    val notifyMessages: Boolean = true
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val REMEMBER_ME = booleanPreferencesKey("remember_me")
        val REMEMBERED_EMAIL = stringPreferencesKey("remembered_email")
        val NOTIFY_OFFERS = booleanPreferencesKey("notify_offers")
        val NOTIFY_SHIPMENTS = booleanPreferencesKey("notify_shipments")
        val NOTIFY_MESSAGES = booleanPreferencesKey("notify_messages")
    }

    val userPreferencesFlow: Flow<UserPreferences> = context.loadxDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserPreferences(
                themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
                language = AppLanguage.fromCode(prefs[Keys.APP_LANGUAGE]),
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                rememberMe = prefs[Keys.REMEMBER_ME] ?: true,
                rememberedEmail = prefs[Keys.REMEMBERED_EMAIL] ?: "",
                notifyOffers = prefs[Keys.NOTIFY_OFFERS] ?: true,
                notifyShipments = prefs[Keys.NOTIFY_SHIPMENTS] ?: true,
                notifyMessages = prefs[Keys.NOTIFY_MESSAGES] ?: true
            )
        }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        context.loadxDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = themeMode.storageKey
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.loadxDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = language.code
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.loadxDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun updateRememberMe(rememberMe: Boolean, email: String) {
        context.loadxDataStore.edit { prefs ->
            prefs[Keys.REMEMBER_ME] = rememberMe
            prefs[Keys.REMEMBERED_EMAIL] = if (rememberMe) email.trim().lowercase() else ""
        }
    }

    suspend fun setNotificationPreferences(
        notifyOffers: Boolean,
        notifyShipments: Boolean,
        notifyMessages: Boolean
    ) {
        context.loadxDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_OFFERS] = notifyOffers
            prefs[Keys.NOTIFY_SHIPMENTS] = notifyShipments
            prefs[Keys.NOTIFY_MESSAGES] = notifyMessages
        }
    }
}
