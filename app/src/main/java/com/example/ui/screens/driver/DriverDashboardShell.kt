package com.example.ui.screens.driver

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Route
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
import com.example.core.model.DriverSection
import com.example.core.model.OfferDirection
import com.example.core.model.ThemeMode
import com.example.data.StreamResult

private data class DriverNavDestination(
    val section: DriverSection,
    val labelRes: Int,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriverDashboardShell(
    session: AuthenticatedSession.StandardUser,
    viewModel: DriverDashboardViewModel,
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

    if (uiState.selectedSection != DriverSection.HOME && uiState.activeConversationId == null) {
        BackHandler {
            viewModel.selectSection(DriverSection.HOME)
        }
    }

    val destinations = remember {
        listOf(
            DriverNavDestination(DriverSection.HOME, R.string.driver_nav_home, Icons.Rounded.Home),
            DriverNavDestination(DriverSection.SMART_MATCHES, R.string.driver_nav_smart_matches, Icons.Rounded.AutoAwesome),
            DriverNavDestination(DriverSection.VEHICLES, R.string.driver_nav_vehicles, Icons.Rounded.DirectionsCar),
            DriverNavDestination(DriverSection.TRIPS, R.string.driver_nav_trips, Icons.Rounded.Route),
            DriverNavDestination(DriverSection.CARGO, R.string.driver_nav_cargo, Icons.Rounded.Inventory2),
            DriverNavDestination(DriverSection.FINANCE, R.string.driver_nav_finance, Icons.Rounded.AccountBalanceWallet),
            DriverNavDestination(DriverSection.MESSAGES, R.string.driver_nav_messages, Icons.Rounded.ChatBubbleOutline),
            DriverNavDestination(DriverSection.PROFILE, R.string.driver_nav_profile, Icons.Rounded.Person)
        )
    }

    val availUpdatedMsg = stringResource(R.string.driver_availability_updated)
    val vehicleSavedMsg = stringResource(R.string.driver_vehicle_saved)
    val vehicleDeletedMsg = stringResource(R.string.driver_vehicle_deleted)
    val vehicleStatusMsg = stringResource(R.string.driver_vehicle_status_updated)
    val tripPublishedMsg = stringResource(R.string.driver_trip_published)
    val tripUpdatedMsg = stringResource(R.string.driver_trip_updated)
    val tripCancelledMsg = stringResource(R.string.driver_trip_cancelled)
    val shipmentUpdatedMsg = stringResource(R.string.driver_shipment_updated)
    val offerSubmittedMsg = stringResource(R.string.driver_offer_submitted)
    val offerBlockedMsg = stringResource(R.string.driver_offer_blocked_msg)
    val offerWithdrawnMsg = stringResource(R.string.driver_offer_withdrawn)
    val bookingAcceptedMsg = stringResource(R.string.driver_booking_accepted)
    val bookingRejectedMsg = stringResource(R.string.driver_booking_rejected)
    val profileSavedMsg = stringResource(R.string.driver_profile_saved)
    val gpsUpdatedMsg = stringResource(R.string.driver_gps_updated_msg)
    val matchSavedMsg = stringResource(R.string.smart_match_saved_msg)
    val matchRemovedMsg = stringResource(R.string.smart_match_removed_msg)
    val directAcceptSuccessMsg = stringResource(R.string.smart_match_accept_success)
    val msgArchivedText = stringResource(R.string.msg_archived_msg)
    val msgReopenedText = stringResource(R.string.msg_reopened_msg)
    val routeLangCode = if (language == AppLanguage.ARABIC) "ar" else "en-US"

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .testTag("driver_dashboard_shell"),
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
                            onClick = { viewModel.selectSection(DriverSection.FINANCE) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("driver_top_finance_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalanceWallet,
                                contentDescription = stringResource(R.string.driver_nav_finance)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.selectSection(DriverSection.MESSAGES) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("driver_top_messages_btn")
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
                                    contentDescription = stringResource(R.string.driver_nav_messages)
                                )
                            }
                        }
                        IconButton(
                            onClick = { showNotificationsDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("driver_notifications_btn")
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
                            onClick = { viewModel.selectSection(DriverSection.PROFILE) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("driver_top_profile_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = stringResource(R.string.driver_nav_profile)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    val primaryTabs = listOf(
                        destinations[0], // HOME
                        destinations[1], // SMART_MATCHES
                        destinations[2], // VEHICLES
                        destinations[3], // TRIPS
                        destinations[4]  // CARGO
                    )
                    NavigationBar(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        primaryTabs.forEach { dest ->
                            NavigationBarItem(
                                selected = uiState.selectedSection == dest.section,
                                onClick = { viewModel.selectSection(dest.section) },
                                icon = {
                                    if (dest.section == DriverSection.SMART_MATCHES && uiState.compatibleSmartMatches.isNotEmpty()) {
                                        BadgedBox(
                                            badge = { Badge { Text(uiState.compatibleSmartMatches.size.toString()) } }
                                        ) {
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
                                modifier = Modifier.testTag("driver_nav_${dest.section.name.lowercase()}")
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
                                    if (dest.section == DriverSection.MESSAGES && uiState.totalUnreadMessagesCount > 0) {
                                        BadgedBox(
                                            badge = { Badge { Text(uiState.totalUnreadMessagesCount.toString()) } }
                                        ) {
                                            Icon(dest.icon, contentDescription = null)
                                        }
                                    } else if (dest.section == DriverSection.SMART_MATCHES && uiState.compatibleSmartMatches.isNotEmpty()) {
                                        BadgedBox(
                                            badge = { Badge { Text(uiState.compatibleSmartMatches.size.toString()) } }
                                        ) {
                                            Icon(dest.icon, contentDescription = null)
                                        }
                                    } else {
                                        Icon(dest.icon, contentDescription = null)
                                    }
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("driver_rail_${dest.section.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (uiState.selectedSection) {
                        DriverSection.HOME -> DriverHomeSection(
                            session = session,
                            uiState = uiState,
                            onAvailabilitySelected = { status ->
                                viewModel.setDriverAvailability(status, availUpdatedMsg)
                            },
                            onRefreshGpsLocation = {
                                viewModel.refreshDriverLocation(
                                    enableSharing = true,
                                    successMessage = gpsUpdatedMsg
                                )
                            },
                            onToggleLocationSharing = { enabled ->
                                viewModel.setLocationSharingEnabled(
                                    enabled = enabled,
                                    successMessage = gpsUpdatedMsg
                                )
                            },
                            onNavigateSection = viewModel::selectSection,
                            onMarkNotificationRead = viewModel::markNotificationRead
                        )

                        DriverSection.SMART_MATCHES -> DriverSmartMatchesSection(
                            uiState = uiState,
                            language = language,
                            onUpdateFilter = viewModel::updateSmartMatchFilter,
                            onToggleSaveMatch = { match, save ->
                                viewModel.toggleSavedMatch(
                                    match = match,
                                    save = save,
                                    savedMessage = matchSavedMsg,
                                    removedMessage = matchRemovedMsg
                                )
                            },
                            onDirectAccept = { match, vehicle ->
                                viewModel.acceptOpenCargoOpportunity(
                                    match = match,
                                    vehicle = vehicle,
                                    successMessage = directAcceptSuccessMsg
                                )
                            },
                            onSubmitOffer = { cargo, vehicle, price, isReturn, msg ->
                                viewModel.submitCargoOffer(
                                    cargo = cargo,
                                    vehicle = vehicle,
                                    proposedPriceDzd = price,
                                    isReturnMatch = isReturn,
                                    message = msg,
                                    duplicateOrInvalidMessage = offerBlockedMsg,
                                    successMessage = offerSubmittedMsg
                                )
                            },
                            onMessageOwner = { ownerUid, ownerName, opId, route ->
                                val matchedOp = uiState.smartMatches.firstOrNull { it.operation.id == opId }?.operation
                                viewModel.startConversationWithOwner(
                                    ownerUid = ownerUid,
                                    ownerName = ownerName,
                                    operationId = opId,
                                    routeSummary = route,
                                    contextType = ConversationContextType.CARGO_REQUEST,
                                    contextTitle = matchedOp?.cargoTitle.orEmpty()
                                )
                            }
                        )

                        DriverSection.VEHICLES -> DriverVehiclesSection(
                            uiState = uiState,
                            onUploadPhoto = viewModel::uploadVehiclePhoto,
                            onSaveVehicle = { id, cat, model, plate, regInfo, year, maxCap, availCap, availStatus, imgs ->
                                viewModel.saveVehicle(
                                    editingVehicleId = id,
                                    category = cat,
                                    brandModel = model,
                                    plateNumber = plate,
                                    registrationInfo = regInfo,
                                    year = year,
                                    maxCapacityKg = maxCap,
                                    availableCapacityKg = availCap,
                                    availabilityStatus = availStatus,
                                    imageUrls = imgs,
                                    successMessage = vehicleSavedMsg
                                )
                            },
                            onUpdateOperationalStatus = { vehicle, cap, avail ->
                                viewModel.updateVehicleOperationalStatus(vehicle, cap, avail, vehicleStatusMsg)
                            },
                            onDeleteVehicle = { vehicleId ->
                                viewModel.deleteVehicle(vehicleId, vehicleDeletedMsg)
                            }
                        )

                        DriverSection.TRIPS -> DriverTripsSection(
                            uiState = uiState,
                            language = language,
                            onComputeRoute = { oLat, oLng, dLat, dLng ->
                                viewModel.computeRoute(oLat, oLng, dLat, dLng, routeLangCode)
                            },
                            onResetRoute = viewModel::resetRouteCalculation,
                            onSaveTrip = { payload ->
                                viewModel.publishOrUpdateTrip(
                                    editingTripId = payload.editingTripId,
                                    vehicle = payload.vehicle,
                                    originWilaya = payload.originWilaya,
                                    destinationWilaya = payload.destinationWilaya,
                                    departureDateMillis = payload.departureDateMillis,
                                    returnDateMillis = payload.returnDateMillis,
                                    availableCapacityKg = payload.availableCapacityKg,
                                    notes = payload.notes,
                                    status = payload.status,
                                    successMessage = if (payload.editingTripId == null) tripPublishedMsg else tripUpdatedMsg,
                                    originCity = payload.originCity,
                                    pickupAddress = payload.pickupAddress,
                                    pickupLatitude = payload.pickupLatitude,
                                    pickupLongitude = payload.pickupLongitude,
                                    destinationCity = payload.destinationCity,
                                    deliveryAddress = payload.deliveryAddress,
                                    destinationLatitude = payload.destinationLatitude,
                                    destinationLongitude = payload.destinationLongitude,
                                    estimatedDistanceKm = payload.estimatedDistanceKm,
                                    estimatedDurationMinutes = payload.estimatedDurationMinutes,
                                    encodedPolyline = payload.encodedPolyline
                                )
                            },
                            onCancelTrip = { id, reason ->
                                viewModel.cancelTrip(id, reason, tripCancelledMsg)
                            },
                            onAdvanceShipment = { op, nextStatus, confirm, problem ->
                                viewModel.advanceShipment(op, nextStatus, confirm, problem, shipmentUpdatedMsg)
                            },
                            onMessageCounterparty = { op ->
                                viewModel.startConversationWithOwner(
                                    ownerUid = op.counterpartyUid(),
                                    ownerName = op.counterpartyName(),
                                    operationId = op.id,
                                    routeSummary = "${op.originWilaya} -> ${op.destinationWilaya}",
                                    contextType = ConversationContextType.SHIPMENT,
                                    contextTitle = op.cargoTitle
                                )
                            },
                            onShowWarning = viewModel::postMessage
                        )

                        DriverSection.CARGO -> DriverCargoOffersSection(
                            uiState = uiState,
                            onSubmitOffer = { cargo, vehicle, price, isReturn, msg ->
                                viewModel.submitCargoOffer(
                                    cargo = cargo,
                                    vehicle = vehicle,
                                    proposedPriceDzd = price,
                                    isReturnMatch = isReturn,
                                    message = msg,
                                    duplicateOrInvalidMessage = offerBlockedMsg,
                                    successMessage = offerSubmittedMsg
                                )
                            },
                            onWithdrawOffer = { offerId ->
                                viewModel.withdrawCargoOffer(offerId, offerWithdrawnMsg)
                            },
                            onAcceptBooking = { offer ->
                                viewModel.acceptBookingRequest(offer, bookingAcceptedMsg)
                            },
                            onRejectBooking = { offer ->
                                viewModel.rejectBookingRequest(offer, bookingRejectedMsg)
                            },
                            onMessageOwner = { ownerUid, ownerName, opId, route ->
                                val op = (uiState.openCargoRequests as? StreamResult.Data)
                                    ?.items
                                    ?.firstOrNull { it.id == opId }
                                val offer = uiState.allOffers.firstOrNull {
                                    it.operationId == opId && it.ownerUid == ownerUid
                                }
                                val ctx = when {
                                    offer?.resolvedDirection() == OfferDirection.OWNER_BOOKING_REQUEST ->
                                        ConversationContextType.BOOKING
                                    offer != null -> ConversationContextType.OFFER
                                    else -> ConversationContextType.CARGO_REQUEST
                                }
                                viewModel.startConversationWithOwner(
                                    ownerUid = ownerUid,
                                    ownerName = ownerName,
                                    operationId = opId,
                                    routeSummary = route,
                                    contextType = ctx,
                                    contextTitle = op?.cargoTitle.orEmpty()
                                )
                            }
                        )

                        DriverSection.FINANCE -> DriverFinanceSection(uiState = uiState)

                        DriverSection.MESSAGES -> DriverMessagesSection(
                            currentDriverUid = session.uid,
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

                        DriverSection.PROFILE -> DriverProfileSection(
                            session = session,
                            uiState = uiState,
                            themeMode = themeMode,
                            language = language,
                            onSelectTheme = onSelectTheme,
                            onSelectLanguage = onSelectLanguage,
                            onRefreshGpsLocation = {
                                viewModel.refreshDriverLocation(
                                    enableSharing = true,
                                    successMessage = gpsUpdatedMsg
                                )
                            },
                            onToggleLocationSharing = { enabled ->
                                viewModel.setLocationSharingEnabled(
                                    enabled = enabled,
                                    successMessage = gpsUpdatedMsg
                                )
                            },
                            onSaveProfile = { name, phone, uri, currentUrl ->
                                viewModel.updateDriverProfile(
                                    fullName = name,
                                    phoneNumber = phone,
                                    photoUri = uri,
                                    currentPhotoUrl = currentUrl,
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
