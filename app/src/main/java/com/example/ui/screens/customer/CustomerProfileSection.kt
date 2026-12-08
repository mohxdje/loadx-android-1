package com.example.ui.screens.customer

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.model.AppLanguage
import com.example.core.model.AuthenticatedSession
import com.example.core.model.NotificationPreferencesDoc
import com.example.core.model.ThemeMode
import com.example.ui.components.NotificationSettingsCard
import com.example.ui.screens.driver.DriverVerifiedChip
import com.example.ui.screens.driver.formatDzd
import com.example.ui.screens.driver.formatTimestampShort

@Composable
fun CustomerProfileSection(
    session: AuthenticatedSession.StandardUser,
    uiState: CustomerDashboardUiState,
    themeMode: ThemeMode,
    language: AppLanguage,
    notifyOffers: Boolean,
    notifyShipments: Boolean,
    notifyMessages: Boolean,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onUpdateNotificationPrefs: (Boolean, Boolean, Boolean) -> Unit,
    onUpdateFirestoreNotificationPreferences: (NotificationPreferencesDoc) -> Unit,
    onSyncDeviceToken: () -> Unit,
    onSaveProfile: (
        fullName: String,
        phoneNumber: String,
        newPhotoUri: Uri?,
        currentPhotoUrl: String
    ) -> Unit,
    onSignOut: () -> Unit
) {
    val profile = session.profile
    var fullName by remember(profile?.fullName) { mutableStateOf(profile?.fullName.orEmpty()) }
    var phoneNumber by remember(profile?.phoneNumber) { mutableStateOf(profile?.phoneNumber.orEmpty()) }
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    val currentPhotoUrl = profile?.photoUrl.orEmpty()

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedPhotoUri = uri
        }
    }

    val isFormValid = fullName.trim().length >= 2 && phoneNumber.trim().length >= 6
    val summary = uiState.financeSummary

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("customer_profile_section"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.customer_profile_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            ElevatedCard(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val previewModel: Any? = pickedPhotoUri ?: currentPhotoUrl.takeIf { it.isNotBlank() }
                    if (previewModel != null) {
                        AsyncImage(
                            model = previewModel,
                            contentDescription = stringResource(R.string.cd_profile_avatar),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(88.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(88.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = stringResource(R.string.cd_profile_avatar),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }

                    if (session.emailVerified) {
                        DriverVerifiedChip()
                    }

                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.driver_change_photo))
                    }

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text(stringResource(R.string.register_full_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = session.email,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.login_email_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phoneNumber,
                        onValueChange = { phoneNumber = it },
                        label = { Text(stringResource(R.string.register_phone)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            onSaveProfile(fullName, phoneNumber, pickedPhotoUri, currentPhotoUrl)
                            pickedPhotoUri = null
                        },
                        enabled = isFormValid && !uiState.isSubmitting && !uiState.isUploadingFile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("customer_save_profile_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (uiState.isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(stringResource(R.string.action_save))
                    }
                }
            }
        }

        item {
            ElevatedCard(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.customer_account_info_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "UID: ${session.uid}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${stringResource(R.string.customer_role_badge)} • ${stringResource(R.string.customer_account_status_label)}: ${profile?.resolvedAccountStatus()?.firestoreValue ?: "ACTIVE"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${stringResource(R.string.customer_reg_date)}: ${formatTimestampShort(profile?.registrationDate)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            ElevatedCard(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.customer_delivery_history_summary),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${stringResource(R.string.customer_stat_completed)}: ${summary.completedDeliveriesCount} • ${stringResource(R.string.customer_stat_active_deliveries)}: ${summary.activeShipmentsCount + summary.acceptedShipmentsCount} • ${stringResource(R.string.customer_stat_cancelled)}: ${summary.cancelledRequestsCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${stringResource(R.string.customer_total_spending)}: ${formatDzd(summary.totalTransportationSpendingDzd)} DZD",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        item {
            NotificationSettingsCard(
                preferences = uiState.notificationPreferences,
                activeDeviceCount = uiState.activeDevicesCount,
                isSubmitting = uiState.isSubmitting,
                onUpdatePreferences = { prefs ->
                    onUpdateFirestoreNotificationPreferences(prefs)
                    onUpdateNotificationPrefs(
                        prefs.bookingsEnabled,
                        prefs.shipmentsEnabled,
                        prefs.messagesEnabled
                    )
                },
                onSyncDeviceToken = onSyncDeviceToken
            )
        }

        item {
            ElevatedCard(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.driver_preferences_section),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { onSelectTheme(mode) },
                                label = {
                                    Text(
                                        when (mode) {
                                            ThemeMode.LIGHT -> stringResource(R.string.prefs_theme_light)
                                            ThemeMode.DARK -> stringResource(R.string.prefs_theme_dark)
                                            ThemeMode.SYSTEM -> stringResource(R.string.prefs_theme_system)
                                        }
                                    )
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = language == AppLanguage.ARABIC,
                            onClick = { onSelectLanguage(AppLanguage.ARABIC) },
                            label = { Text(stringResource(R.string.prefs_lang_arabic)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = language == AppLanguage.ENGLISH,
                            onClick = { onSelectLanguage(AppLanguage.ENGLISH) },
                            label = { Text(stringResource(R.string.prefs_lang_english)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("customer_logout_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_sign_out))
            }
        }
    }
}
