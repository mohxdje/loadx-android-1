package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.AppLanguage
import com.example.core.model.ThemeMode
import com.example.core.preferences.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name and default arabic slogan match brand`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("LOADX", context.getString(R.string.app_name))
        assertEquals("تحرك بذكاء. اربح أكثر.", context.getString(R.string.app_slogan))
    }

    @Test
    fun `english configuration resolves english slogan`() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val config = Configuration(base.resources.configuration).apply {
            setLocale(Locale.ENGLISH)
        }
        val enContext = base.createConfigurationContext(config)
        assertEquals("Move smart. Earn more.", enContext.getString(R.string.app_slogan))
    }

    @Test
    fun `preferences repository defaults and persists theme language and onboarding`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = UserPreferencesRepository(context)

        val initial = repo.userPreferencesFlow.first()
        assertEquals(ThemeMode.SYSTEM, initial.themeMode)
        assertEquals(AppLanguage.ARABIC, initial.language)
        assertFalse(initial.onboardingCompleted)

        repo.setThemeMode(ThemeMode.DARK)
        repo.setLanguage(AppLanguage.ENGLISH)
        repo.setOnboardingCompleted(true)

        val updated = repo.userPreferencesFlow.first()
        assertEquals(ThemeMode.DARK, updated.themeMode)
        assertEquals(AppLanguage.ENGLISH, updated.language)
        assertTrue(updated.onboardingCompleted)
    }
}
