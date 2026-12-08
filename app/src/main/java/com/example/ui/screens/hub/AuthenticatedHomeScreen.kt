package com.example.ui.screens.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.AppLanguage
import com.example.core.model.AuthenticatedSession
import com.example.core.model.ThemeMode
import com.example.ui.components.LanguageTogglePill
import com.example.ui.components.LoadxBrandMark
import com.example.ui.components.ThemeSelectorRow
import com.example.ui.screens.auth.BlueVerifiedBadge
import com.example.ui.screens.auth.labelStringRes
import com.example.ui.theme.LoadxAccentOrange
import com.example.ui.theme.LoadxDarkPrimary
import com.example.ui.theme.LoadxLightPrimary
import com.example.ui.theme.LocalLoadxColors
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthenticatedHomeScreen(
    session: AuthenticatedSession,
    themeMode: ThemeMode,
    language: AppLanguage,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onOpenPreferences: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onSignOut: () -> Unit
) {
    val loadxColors = LocalLoadxColors.current

    val displayName = when (session) {
        is AuthenticatedSession.StandardUser ->
            session.profile?.fullName?.ifBlank { session.email } ?: session.email
        is AuthenticatedSession.ExecutiveAdmin -> session.fullName
    }

    val formattedRegistrationDate = remember(session, language) {
        val ts = (session as? AuthenticatedSession.StandardUser)?.profile?.registrationDate
        ts?.toDate()?.let { date ->
            DateFormat.getDateInstance(DateFormat.MEDIUM).format(date)
        } ?: DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date())
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("authenticated_home_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { LoadxBrandMark(iconSize = 36.dp) },
                actions = {
                    LanguageTogglePill(
                        currentLanguage = language,
                        onToggleLanguage = onSelectLanguage
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = onOpenPreferences,
                        modifier = Modifier.testTag("hub_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.cd_settings_button),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Verified Session Hero Banner
            item {
                Surface(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = loadxColors.brandNavy,
                    shadowElevation = 4.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        loadxColors.brandNavy,
                                        loadxColors.brandNavyElevated,
                                        LoadxLightPrimary.copy(alpha = 0.35f)
                                    )
                                )
                            )
                            .padding(22.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = LoadxAccentOrange.copy(alpha = 0.2f),
                                    border = BorderStroke(1.dp, LoadxAccentOrange.copy(alpha = 0.6f))
                                ) {
                                    Text(
                                        text = stringResource(R.string.auth_home_badge),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color(0xFFFDBA74),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }

                                // Blue Verified badge ONLY when Firebase Auth confirms emailVerified == true
                                if (session.emailVerified) {
                                    BlueVerifiedBadge()
                                }
                            }

                            Text(
                                text = stringResource(R.string.auth_home_welcome, displayName),
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )

                            Text(
                                text = stringResource(R.string.app_slogan),
                                style = MaterialTheme.typography.titleMedium,
                                color = LoadxDarkPrimary
                            )

                            Text(
                                text = stringResource(R.string.auth_home_phase_note),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }
                }
            }

            // Authenticated Firestore Profile / Executive Record Card
            item {
                Card(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProfileInfoRow(
                            icon = Icons.Rounded.Email,
                            label = stringResource(R.string.profile_email_label),
                            value = session.email
                        )

                        when (session) {
                            is AuthenticatedSession.StandardUser -> {
                                val profile = session.profile
                                if (profile != null) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    ProfileInfoRow(
                                        icon = Icons.Rounded.Phone,
                                        label = stringResource(R.string.profile_phone_label),
                                        value = profile.phoneNumber
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    val roleLabel = profile.resolvedAccountType()
                                        ?.let { stringResource(it.labelStringRes()) }
                                        ?: profile.accountType
                                    ProfileInfoRow(
                                        icon = Icons.Rounded.Badge,
                                        label = stringResource(R.string.profile_role_label),
                                        value = roleLabel
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    ProfileInfoRow(
                                        icon = Icons.Rounded.Shield,
                                        label = stringResource(R.string.profile_status_label),
                                        value = stringResource(profile.resolvedAccountStatus().labelStringRes())
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    ProfileInfoRow(
                                        icon = Icons.Rounded.CalendarMonth,
                                        label = stringResource(R.string.profile_reg_date_label),
                                        value = formattedRegistrationDate
                                    )
                                }
                            }

                            is AuthenticatedSession.ExecutiveAdmin -> {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                ProfileInfoRow(
                                    icon = Icons.Rounded.AdminPanelSettings,
                                    label = stringResource(R.string.admin_role_label),
                                    value = "${stringResource(R.string.badge_executive)} • ${session.role.name}"
                                )
                            }
                        }
                    }
                }
            }

            // Quick Persistent Theme & Language Controls Card
            item {
                Card(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Palette,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.hub_quick_controls_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            OutlinedButton(
                                onClick = onOpenPreferences,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.hub_settings_button),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        ThemeSelectorRow(
                            selectedTheme = themeMode,
                            onSelectTheme = onSelectTheme
                        )
                    }
                }
            }

            // Replay Onboarding & Sign Out Actions
            item {
                Column(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onReplayOnboarding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("hub_replay_onboarding_button"),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Replay,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.hub_replay_onboarding),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("auth_home_sign_out_button"),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_sign_out),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ProfileInfoRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
