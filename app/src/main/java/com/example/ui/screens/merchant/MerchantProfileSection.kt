package com.example.ui.screens.merchant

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
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.UploadFile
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.example.core.model.CompanyVerificationStatus
import com.example.core.model.NotificationPreferencesDoc
import com.example.core.model.ThemeMode
import com.example.ui.components.NotificationSettingsCard
import com.example.ui.screens.driver.DriverStatusBadge

@Composable
fun MerchantProfileSection(
    session: AuthenticatedSession.StandardUser,
    uiState: MerchantDashboardUiState,
    themeMode: ThemeMode,
    language: AppLanguage,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onUploadCompanyDoc: (Uri, (String) -> Unit) -> Unit,
    onSaveProfile: (
        fullName: String,
        phoneNumber: String,
        companyName: String,
        businessActivity: String,
        businessAddress: String,
        newPhotoUri: Uri?,
        currentPhotoUrl: String,
        companyDocumentUrls: List<String>,
        submitForVerification: Boolean
    ) -> Unit,
    onUpdateNotificationPreferences: (NotificationPreferencesDoc) -> Unit,
    onSyncDeviceToken: () -> Unit,
    onSignOut: () -> Unit
) {
    val profile = session.profile
    var fullName by remember(profile?.fullName) { mutableStateOf(profile?.fullName.orEmpty()) }
    var phoneNumber by remember(profile?.phoneNumber) { mutableStateOf(profile?.phoneNumber.orEmpty()) }
    var companyName by remember(profile?.companyName) { mutableStateOf(profile?.companyName.orEmpty()) }
    var businessActivity by remember(profile?.businessActivity) { mutableStateOf(profile?.businessActivity.orEmpty()) }
    var businessAddress by remember(profile?.businessAddress) { mutableStateOf(profile?.businessAddress.orEmpty()) }
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    val currentPhotoUrl = profile?.photoUrl.orEmpty()

    val documentUrls = remember(profile?.companyDocumentUrls) {
        mutableStateListOf<String>().apply {
            addAll(profile?.companyDocumentUrls.orEmpty())
        }
    }

    val verificationStatus = profile?.resolvedCompanyVerificationStatus() ?: CompanyVerificationStatus.UNSUBMITTED
    val (badgeBg, badgeFg) = verificationStatus.badgeColors()

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedPhotoUri = uri
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onUploadCompanyDoc(uri) { url ->
                if (url.isNotBlank() && url !in documentUrls) {
                    documentUrls.add(url)
                }
            }
        }
    }

    val isFormValid = fullName.trim().length >= 2 &&
        phoneNumber.trim().length >= 6 &&
        companyName.trim().length >= 2 &&
        businessActivity.trim().length >= 2 &&
        businessAddress.trim().length >= 3

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("merchant_profile_section"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.merchant_profile_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                DriverStatusBadge(
                    label = verificationStatus.localizedLabel(),
                    containerColor = badgeBg,
                    contentColor = badgeFg
                )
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
                                imageVector = Icons.Rounded.Business,
                                contentDescription = stringResource(R.string.cd_profile_avatar),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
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
                    OutlinedTextField(
                        value = companyName,
                        onValueChange = { companyName = it },
                        label = { Text(stringResource(R.string.merchant_company_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = businessActivity,
                        onValueChange = { businessActivity = it },
                        label = { Text(stringResource(R.string.merchant_business_activity)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = businessAddress,
                        onValueChange = { businessAddress = it },
                        label = { Text(stringResource(R.string.merchant_business_address)) },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 2
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.merchant_company_docs_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.merchant_docs_count_format, documentUrls.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            documentUrls.forEachIndexed { index, url ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Description,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "#${index + 1} • ${url.substringAfterLast('/').take(28)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    documentPicker.launch(arrayOf("application/pdf", "image/*"))
                                },
                                enabled = !uiState.isUploadingFile && !uiState.isSubmitting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                if (uiState.isUploadingFile) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                } else {
                                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(stringResource(R.string.merchant_upload_doc))
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onSaveProfile(
                                fullName,
                                phoneNumber,
                                companyName,
                                businessActivity,
                                businessAddress,
                                pickedPhotoUri,
                                currentPhotoUrl,
                                documentUrls.toList(),
                                false
                            )
                            pickedPhotoUri = null
                        },
                        enabled = isFormValid && !uiState.isSubmitting && !uiState.isUploadingFile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("merchant_save_profile_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (uiState.isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(stringResource(R.string.merchant_save_profile))
                    }

                    OutlinedButton(
                        onClick = {
                            onSaveProfile(
                                fullName,
                                phoneNumber,
                                companyName,
                                businessActivity,
                                businessAddress,
                                pickedPhotoUri,
                                currentPhotoUrl,
                                documentUrls.toList(),
                                true
                            )
                            pickedPhotoUri = null
                        },
                        enabled = isFormValid &&
                            documentUrls.isNotEmpty() &&
                            !uiState.isSubmitting &&
                            !uiState.isUploadingFile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("merchant_submit_verif_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.merchant_submit_verification))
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
            NotificationSettingsCard(
                preferences = uiState.notificationPreferences,
                activeDeviceCount = uiState.activeDevicesCount,
                isSubmitting = uiState.isSubmitting,
                onUpdatePreferences = onUpdateNotificationPreferences,
                onSyncDeviceToken = onSyncDeviceToken
            )
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("merchant_logout_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_sign_out))
            }
        }
    }
}
