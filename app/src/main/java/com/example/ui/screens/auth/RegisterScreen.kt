package com.example.ui.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.AccountType
import com.example.ui.theme.LocalLoadxColors

private enum class LegalDialogType {
    TERMS,
    PRIVACY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(
    state: RegisterFormState,
    onFullNameChanged: (String) -> Unit,
    onEmailChanged: (String) -> Unit,
    onPhoneChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onConfirmPasswordChanged: (String) -> Unit,
    onAccountTypeSelected: (AccountType) -> Unit,
    onTermsChecked: (Boolean) -> Unit,
    onPrivacyChecked: (Boolean) -> Unit,
    onSubmitRegistration: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()
    val loadxColors = LocalLoadxColors.current
    var activeLegalDialog by remember { mutableStateOf<LegalDialogType?>(null) }

    if (activeLegalDialog != null) {
        val isTerms = activeLegalDialog == LegalDialogType.TERMS
        AlertDialog(
            onDismissRequest = { activeLegalDialog = null },
            title = {
                Text(
                    text = stringResource(
                        if (isTerms) R.string.terms_dialog_title else R.string.privacy_dialog_title
                    )
                )
            },
            text = {
                Text(
                    text = stringResource(
                        if (isTerms) R.string.terms_dialog_body else R.string.privacy_dialog_body
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { activeLegalDialog = null }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("register_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.register_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("register_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back_button)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.register_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (state.submitErrorRes != null) {
                    AuthMessageBanner(
                        message = stringResource(state.submitErrorRes),
                        isError = true,
                        modifier = Modifier.testTag("register_error_banner")
                    )
                }

                LoadxOutlinedField(
                    value = state.fullName,
                    onValueChange = onFullNameChanged,
                    label = stringResource(R.string.register_full_name),
                    leadingIcon = Icons.Rounded.Person,
                    errorRes = state.fullNameErrorRes,
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next,
                    enabled = !state.isLoading,
                    modifier = Modifier.testTag("register_full_name_input")
                )

                LoadxOutlinedField(
                    value = state.email,
                    onValueChange = onEmailChanged,
                    label = stringResource(R.string.login_email_label),
                    placeholder = stringResource(R.string.login_email_hint),
                    leadingIcon = Icons.Rounded.Email,
                    errorRes = state.emailErrorRes,
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                    enabled = !state.isLoading,
                    modifier = Modifier.testTag("register_email_input")
                )

                LoadxOutlinedField(
                    value = state.phoneNumber,
                    onValueChange = onPhoneChanged,
                    label = stringResource(R.string.register_phone),
                    placeholder = stringResource(R.string.register_phone_hint),
                    leadingIcon = Icons.Rounded.Phone,
                    errorRes = state.phoneErrorRes,
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Next,
                    enabled = !state.isLoading,
                    modifier = Modifier.testTag("register_phone_input")
                )

                LoadxPasswordField(
                    value = state.password,
                    onValueChange = onPasswordChanged,
                    label = stringResource(R.string.login_password_label),
                    leadingIcon = Icons.Rounded.Lock,
                    errorRes = state.passwordErrorRes,
                    imeAction = ImeAction.Next,
                    enabled = !state.isLoading,
                    modifier = Modifier.testTag("register_password_input")
                )

                LoadxPasswordField(
                    value = state.confirmPassword,
                    onValueChange = onConfirmPasswordChanged,
                    label = stringResource(R.string.register_confirm_password),
                    leadingIcon = Icons.Rounded.Lock,
                    errorRes = state.confirmPasswordErrorRes,
                    imeAction = ImeAction.Done,
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    enabled = !state.isLoading,
                    modifier = Modifier.testTag("register_confirm_password_input")
                )

                // Account Type Selector (Single Selection)
                Text(
                    text = stringResource(R.string.register_account_type_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AccountTypeOptionCard(
                        title = stringResource(R.string.role_driver),
                        description = stringResource(R.string.role_driver_desc),
                        icon = Icons.Rounded.LocalShipping,
                        selected = state.selectedAccountType == AccountType.DRIVER,
                        enabled = !state.isLoading,
                        onClick = { onAccountTypeSelected(AccountType.DRIVER) },
                        testTag = "role_card_driver"
                    )
                    AccountTypeOptionCard(
                        title = stringResource(R.string.role_merchant),
                        description = stringResource(R.string.role_merchant_desc),
                        icon = Icons.Rounded.Storefront,
                        selected = state.selectedAccountType == AccountType.MERCHANT,
                        enabled = !state.isLoading,
                        onClick = { onAccountTypeSelected(AccountType.MERCHANT) },
                        testTag = "role_card_merchant"
                    )
                    AccountTypeOptionCard(
                        title = stringResource(R.string.role_customer),
                        description = stringResource(R.string.role_customer_desc),
                        icon = Icons.Rounded.Person,
                        selected = state.selectedAccountType == AccountType.CUSTOMER,
                        enabled = !state.isLoading,
                        onClick = { onAccountTypeSelected(AccountType.CUSTOMER) },
                        testTag = "role_card_customer"
                    )
                }

                if (state.accountTypeErrorRes != null) {
                    Text(
                        text = stringResource(state.accountTypeErrorRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Separate Mandatory Terms & Conditions + Privacy Policy Checkboxes
                LegalConsentRow(
                    checked = state.acceptedTerms,
                    label = stringResource(R.string.register_accept_terms),
                    linkLabel = stringResource(R.string.register_view_terms),
                    errorRes = state.termsErrorRes,
                    enabled = !state.isLoading,
                    onCheckedChange = onTermsChecked,
                    onViewDocument = { activeLegalDialog = LegalDialogType.TERMS },
                    testTag = "register_terms_checkbox"
                )

                LegalConsentRow(
                    checked = state.acceptedPrivacy,
                    label = stringResource(R.string.register_accept_privacy),
                    linkLabel = stringResource(R.string.register_view_privacy),
                    errorRes = state.privacyErrorRes,
                    enabled = !state.isLoading,
                    onCheckedChange = onPrivacyChecked,
                    onViewDocument = { activeLegalDialog = LegalDialogType.PRIVACY },
                    testTag = "register_privacy_checkbox"
                )

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        onSubmitRegistration()
                    },
                    enabled = !state.isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("register_submit_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = loadxColors.accentOrange,
                        contentColor = Color.White
                    )
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = Color.White
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.register_submit),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.register_already_have_account),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = onNavigateBack,
                        enabled = !state.isLoading,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(
                            text = stringResource(R.string.register_sign_in),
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
private fun AccountTypeOptionCard(
    title: String,
    description: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(24.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = if (selected) {
                    Icons.Rounded.CheckCircle
                } else {
                    Icons.Rounded.RadioButtonUnchecked
                },
                contentDescription = null,
                tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline
                }
            )
        }
    }
}

@Composable
private fun LegalConsentRow(
    checked: Boolean,
    label: String,
    linkLabel: String,
    errorRes: Int?,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onViewDocument: () -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .minimumInteractiveComponentSize()
                    .clickable(enabled = enabled) { onCheckedChange(!checked) }
                    .testTag(testTag),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    enabled = enabled
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            TextButton(
                onClick = onViewDocument,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(
                    text = linkLabel,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
        if (errorRes != null) {
            Text(
                text = stringResource(errorRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
    }
}
