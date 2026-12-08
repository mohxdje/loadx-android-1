package com.example.ui.screens.merchant

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.model.AppLanguage
import com.example.core.model.AuthenticatedSession
import com.example.core.model.ConversationContextType
import com.example.core.model.ConversationStatus
import com.example.core.model.MerchantSection
import com.example.core.model.OfferDirection
import com.example.core.model.ThemeMode

private data class MerchantNavDestination(
    val section: MerchantSection,
    val labelRes: Int,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MerchantDashboardShell(
    session: AuthenticatedSession.StandardUser,
    viewModel: MerchantDashboardViewModel,
    themeMode: ThemeMode,
    language: AppLanguage,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSignOut: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showNotificationsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    if (uiState.selectedSection != MerchantSection.HOME && uiState.activeConversationId == null) {
        BackHandler { viewModel.selectSection(MerchantSection.HOME) }
    }

    val destinations = remember {
        listOf(
            MerchantNavDestination(MerchantSection.HOME, R.string.merchant_nav_home, Icons.Rounded.Home),
            MerchantNavDestination(MerchantSection.CARGO, R.string.merchant_nav_cargo, Icons.Rounded.Inventory2),
            MerchantNavDestination(MerchantSection.DRIVERS, R.string.merchant_nav_drivers, Icons.Rounded.Search),
            MerchantNavDestination(MerchantSection.OFFERS, R.string.merchant_nav_offers, Icons.Rounded.LocalOffer),
            MerchantNavDestination(MerchantSection.SHIPMENTS, R.string.merchant_nav_shipments, Icons.Rounded.LocalShipping),
            MerchantNavDestination(MerchantSection.FINANCE, R.string.merchant_nav_finance, Icons.Rounded.AccountBalanceWallet),
            MerchantNavDestination(MerchantSection.MESSAGES, R.string.merchant_nav_messages, Icons.Rounded.ChatBubbleOutline),
            MerchantNavDestination(MerchantSection.PROFILE, R.string.merchant_nav_profile, Icons.Rounded.Business)
        )
    }

    val cargoSavedMsg = stringResource(R.string.merchant_cargo_saved)
    val cargoCancelledMsg = stringResource(R.string.merchant_cargo_cancelled)
    val cargoDeletedMsg = stringResource(R.string.merchant_cargo_deleted)
    val bookingSentMsg = stringResource(R.string.merchant_booking_sent)
    val offerAcceptedMsg = stringResource(R.string.merchant_offer_accepted)
    val offerRejectedMsg = stringResource(R.string.merchant_offer_rejected)
    val completionMsg = stringResource(R.string.merchant_completion_confirmed)
    val problemMsg = stringResource(R.string.merchant_problem_reported)
    val shipmentCancelledMsg = stringResource(R.string.merchant_shipment_cancelled)
    val driverRatedMsg = stringResource(R.string.merchant_driver_rated)
    val profileSavedMsg = stringResource(R.string.merchant_profile_saved)
    val msgArchivedText = stringResource(R.string.msg_archived_msg)
    val msgReopenedText = stringResource(R.string.msg_reopened_msg)
    val routeLangCode = if (language == AppLanguage.ARABIC) "ar" else "en-US"

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .testTag("merchant_dashboard_shell"),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_loadx_mark_1796488236372),
                                contentDescription = stringResource(R.string.cd_loadx_logo),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = stringResource(R.string.app_slogan),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { viewModel.selectSection(MerchantSection.FINANCE) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("merchant_top_finance_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalanceWallet,
                                contentDescription = stringResource(R.string.merchant_nav_finance)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.selectSection(MerchantSection.MESSAGES) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("merchant_top_messages_btn")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (uiState.totalUnreadMessagesCount > 0) {
                                        Badge { Text(uiState.totalUnreadMessagesCount.toString()) }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChatBubbleOutline,
                                    contentDescription = stringResource(R.string.merchant_nav_messages)
                                )
                            }
                        }
                        IconButton(
                            onClick = { showNotificationsDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("merchant_notifications_btn")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (uiState.unreadNotificationsCount > 0) {
                                        Badge { Text(uiState.unreadNotificationsCount.toString()) }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Notifications,
                                    contentDescription = stringResource(R.string.cd_notifications_button)
                                )
                            }
                        }
                        IconButton(
                            onClick = { viewModel.selectSection(MerchantSection.PROFILE) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("merchant_top_profile_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Business,
                                contentDescription = stringResource(R.string.merchant_nav_profile)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    val primaryTabs = destinations.take(5)
                    NavigationBar(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        primaryTabs.forEach { dest ->
                            NavigationBarItem(
                                selected = uiState.selectedSection == dest.section,
                                onClick = { viewModel.selectSection(dest.section) },
                                icon = {
                                    if (dest.section == MerchantSection.OFFERS && uiState.pendingIncomingOffers.isNotEmpty()) {
                                        BadgedBox(badge = { Badge { Text(uiState.pendingIncomingOffers.size.toString()) } }) {
                                            Icon(dest.icon, contentDescription = null)
                                        }
                                    } else {
                                        Icon(dest.icon, contentDescription = null)
                                    }
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("merchant_nav_${dest.section.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        Spacer(Modifier.size(8.dp))
                        destinations.forEach { dest ->
                            NavigationRailItem(
                                selected = uiState.selectedSection == dest.section,
                                onClick = { viewModel.selectSection(dest.section) },
                                icon = {
                                    if (dest.section == MerchantSection.MESSAGES && uiState.totalUnreadMessagesCount > 0) {
                                        BadgedBox(
                                            badge = { Badge { Text(uiState.totalUnreadMessagesCount.toString()) } }
                                        ) {
                                            Icon(dest.icon, contentDescription = null)
                                        }
                                    } else if (dest.section == MerchantSection.OFFERS && uiState.pendingIncomingOffers.isNotEmpty()) {
                                        BadgedBox(
                                            badge = { Badge { Text(uiState.pendingIncomingOffers.size.toString()) } }
                                        ) {
                                            Icon(dest.icon, contentDescription = null)
                                        }
                                    } else {
                                        Icon(dest.icon, contentDescription = null)
                                    }
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("merchant_rail_${dest.section.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (uiState.selectedSection) {
                        MerchantSection.HOME -> MerchantHomeSection(
                            session = session,
                            uiState = uiState,
                            onNavigateSection = viewModel::selectSection,
                            onMarkNotificationRead = viewModel::markNotificationRead
                        )

                        MerchantSection.CARGO -> MerchantCargoSection(
                            uiState = uiState,
                            language = language,
                            onComputeRoute = { oLat, oLng, dLat, dLng ->
                                viewModel.computeRoute(oLat, oLng, dLat, dLng, routeLangCode)
                            },
                            onResetRoute = viewModel::resetRouteCalculation,
                            onUploadCargoImage = viewModel::uploadCargoImage,
                            onSaveCargo = { id, draft ->
                                viewModel.saveCargoRequest(id, draft, cargoSavedMsg)
                            },
                            onCancelCargo = { id, reason ->
                                viewModel.cancelCargoRequest(id, reason, cargoCancelledMsg)
                            },
                            onDeleteCargo = { id ->
                                viewModel.deleteCargoRequest(id, cargoDeletedMsg)
                            },
                            onFindDriversForCargo = { cargoId ->
                                viewModel.updateSearchFilter { it.copy(selectedCargoId = cargoId) }
                                viewModel.selectSection(MerchantSection.DRIVERS)
                            },
                            onSendBooking = { driverUid, driverName, vehicle, cargo, price, isReturn, msg ->
                                viewModel.sendBookingRequest(
                                    driverUid = driverUid,
                                    driverName = driverName,
                                    vehicle = vehicle,
                                    cargo = cargo,
                                    proposedPriceDzd = price,
                                    isReturnMatch = isReturn,
                                    message = msg,
                                    successMessage = bookingSentMsg
                                )
                            },
                            onContactDriver = { driverUid, driverName, opId, route ->
                                val cargo = uiState.cargoRequests.firstOrNull { it.id == opId }
                                viewModel.startConversationWithDriver(
                                    driverUid = driverUid,
                                    driverName = driverName,
                                    operationId = opId,
                                    routeSummary = route,
                                    contextType = ConversationContextType.CARGO_REQUEST,
                                    contextTitle = cargo?.cargoTitle.orEmpty()
                                )
                            },
                            onShowValidationError = viewModel::postMessage
                        )

                        MerchantSection.DRIVERS -> MerchantDriversSection(
                            uiState = uiState,
                            language = language,
                            onUpdateFilter = viewModel::updateSearchFilter,
                            onResetFilter = viewModel::resetSearchFilter,
                            onSendBooking = { driverUid, driverName, vehicle, cargo, price, isReturn, msg ->
                                viewModel.sendBookingRequest(
                                    driverUid = driverUid,
                                    driverName = driverName,
                                    vehicle = vehicle,
                                    cargo = cargo,
                                    proposedPriceDzd = price,
                                    isReturnMatch = isReturn,
                                    message = msg,
                                    successMessage = bookingSentMsg
                                )
                            },
                            onContactDriver = { driverUid, driverName, opId, route ->
                                val cargo = uiState.openCargoRequests.firstOrNull { it.id == opId }
                                val ctx = if (opId.isBlank()) {
                                    ConversationContextType.GENERAL
                                } else {
                                    ConversationContextType.CARGO_REQUEST
                                }
                                viewModel.startConversationWithDriver(
                                    driverUid = driverUid,
                                    driverName = driverName,
                                    operationId = opId,
                                    routeSummary = route,
                                    contextType = ctx,
                                    contextTitle = cargo?.cargoTitle.orEmpty()
                                )
                            }
                        )

                        MerchantSection.OFFERS -> MerchantOffersSection(
                            uiState = uiState,
                            onAcceptOffer = { offer ->
                                viewModel.acceptDriverOffer(offer, offerAcceptedMsg)
                            },
                            onRejectOffer = { offer ->
                                viewModel.rejectDriverOffer(offer, offerRejectedMsg)
                            },
                            onContactDriver = { driverUid, driverName, opId, route ->
                                val offer = uiState.allOffers.firstOrNull {
                                    it.driverUid == driverUid && it.operationId == opId
                                }
                                val cargo = uiState.cargoRequests.firstOrNull { it.id == opId }
                                val ctx = if (offer?.resolvedDirection() == OfferDirection.OWNER_BOOKING_REQUEST) {
                                    ConversationContextType.BOOKING
                                } else {
                                    ConversationContextType.OFFER
                                }
                                viewModel.startConversationWithDriver(
                                    driverUid = driverUid,
                                    driverName = driverName,
                                    operationId = opId,
                                    routeSummary = route,
                                    contextType = ctx,
                                    contextTitle = cargo?.cargoTitle.orEmpty()
                                )
                            }
                        )

                        MerchantSection.SHIPMENTS -> MerchantShipmentsSection(
                            currentMerchantUid = session.uid,
                            uiState = uiState,
                            onConfirmCompletion = { shipment ->
                                viewModel.confirmShipmentCompletion(shipment, completionMsg)
                            },
                            onReportProblem = { shipment, note ->
                                viewModel.reportShipmentProblem(shipment, note, problemMsg)
                            },
                            onCancelAcceptedShipment = { shipment, reason ->
                                viewModel.cancelAcceptedShipment(shipment, reason, shipmentCancelledMsg)
                            },
                            onRateDriver = { shipment, rating, comment ->
                                viewModel.submitDriverReview(shipment, rating, comment, driverRatedMsg)
                            },
                            onContactDriver = { driverUid, driverName, opId, route ->
                                val ship = uiState.shipments.firstOrNull { it.id == opId }
                                viewModel.startConversationWithDriver(
                                    driverUid = driverUid,
                                    driverName = driverName,
                                    operationId = opId,
                                    routeSummary = route,
                                    contextType = ConversationContextType.SHIPMENT,
                                    contextTitle = ship?.cargoTitle.orEmpty()
                                )
                            }
                        )

                        MerchantSection.FINANCE -> MerchantFinanceSection(uiState = uiState)

                        MerchantSection.MESSAGES -> MerchantMessagesSection(
                            currentMerchantUid = session.uid,
                            uiState = uiState,
                            onOpenConversation = viewModel::openConversation,
                            onCloseConversation = viewModel::closeConversationDetail,
                            onReturnToPreviousSection = viewModel::returnToPreviousSection,
                            onSendMessage = viewModel::sendChatMessage,
                            onRetryMessage = viewModel::retryChatMessage,
                            onDiscardFailedMessage = viewModel::discardFailedMessage,
                            onLoadOlderMessages = viewModel::loadOlderMessages,
                            onToggleArchive = { conv, nextStatus ->
                                val feedback = if (nextStatus == ConversationStatus.ARCHIVED) {
                                    msgArchivedText
                                } else {
                                    msgReopenedText
                                }
                                viewModel.toggleConversationStatus(conv, nextStatus, feedback)
                            }
                        )

                        MerchantSection.PROFILE -> MerchantProfileSection(
                            session = session,
                            uiState = uiState,
                            themeMode = themeMode,
                            language = language,
                            onSelectTheme = onSelectTheme,
                            onSelectLanguage = onSelectLanguage,
                            onUploadCompanyDoc = viewModel::uploadCompanyDocument,
                            onSaveProfile = { fullName, phone, company, activity, address, photoUri, photoUrl, docUrls, submitVerif ->
                                viewModel.updateMerchantProfile(
                                    fullName = fullName,
                                    phoneNumber = phone,
                                    companyName = company,
                                    businessActivity = activity,
                                    businessAddress = address,
                                    photoUri = photoUri,
                                    currentPhotoUrl = photoUrl,
                                    companyDocumentUrls = docUrls,
                                    submitForVerification = submitVerif,
                                    successMessage = profileSavedMsg
                                )
                            },
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }

    if (showNotificationsDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = { Text(stringResource(R.string.driver_notifications_title)) },
            text = {
                if (uiState.allNotifications.isEmpty()) {
                    Text(stringResource(R.string.driver_notifications_empty))
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(uiState.allNotifications, key = { it.id }) { notif ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (notif.read) {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(notif.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        Text(notif.message, style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (!notif.read) {
                                        TextButton(
                                            onClick = { viewModel.markNotificationRead(notif.id) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text(stringResource(R.string.driver_mark_read))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showNotificationsDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }
}
