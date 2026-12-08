package com.example.core.localization

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.core.model.AppLanguage
import java.util.Locale

private class LocalizedActivityContextWrapper(
    activityBase: Context,
    private val localizedContext: Context
) : ContextWrapper(activityBase) {
    override fun getResources(): Resources = localizedContext.resources

    override fun getAssets(): AssetManager = localizedContext.assets

    override fun createConfigurationContext(overrideConfiguration: Configuration): Context =
        localizedContext.createConfigurationContext(overrideConfiguration)
}

@Composable
fun ProvideLocalizedContext(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val baseConfiguration = LocalConfiguration.current
    val hostActivity = remember(baseContext) { baseContext.findComponentActivity() }
    val activityResultRegistryOwner = LocalActivityResultRegistryOwner.current ?: hostActivity
    val onBackPressedDispatcherOwner = LocalOnBackPressedDispatcherOwner.current ?: hostActivity

    val localizedContext = remember(language, baseContext, baseConfiguration) {
        val locale = Locale.forLanguageTag(language.code)
        Locale.setDefault(locale)
        val config = Configuration(baseConfiguration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        val configContext = baseContext.createConfigurationContext(config)
        LocalizedActivityContextWrapper(
            activityBase = baseContext,
            localizedContext = configContext
        )
    }

    val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    val providedValues = buildList<ProvidedValue<*>> {
        add(LocalContext provides localizedContext)
        add(LocalConfiguration provides localizedContext.resources.configuration)
        add(LocalLayoutDirection provides layoutDirection)
        if (activityResultRegistryOwner != null) {
            add(LocalActivityResultRegistryOwner provides activityResultRegistryOwner)
        }
        if (onBackPressedDispatcherOwner != null) {
            add(LocalOnBackPressedDispatcherOwner provides onBackPressedDispatcherOwner)
        }
    }

    CompositionLocalProvider(
        values = providedValues.toTypedArray(),
        content = content
    )
}

tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}
