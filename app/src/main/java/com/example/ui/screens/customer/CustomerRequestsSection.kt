package com.example.ui.screens.customer

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.model.AlgerianWilayas
import com.example.core.model.AppLanguage
import com.example.core.model.CargoCategory
import com.example.core.model.CargoRequestDraft
import com.example.core.model.CargoRequestValidator
import com.example.core.model.CargoValidationError
import com.example.core.model.DriverPublicProfile
import com.example.core.model.DriverSearchFilter
import com.example.core.model.DriverSearchMatch
import com.example.core.model.LocationPointSelection
import com.example.core.model.Operation
import com.example.core.model.OperationStatus
import com.example.core.model.RouteCalculationResult
import com.example.core.model.Vehicle
import com.example.core.model.VehicleCategory
import com.example.data.StreamResult
import com.example.domain.SmartMatchingEngine
import com.example.ui.components.CompareCompatibleDriversDialog
import com.example.ui.components.LiveCompatibleDriversPreviewCard
import com.example.ui.components.OperationRouteDetailsSection
import com.example.ui.components.RouteSummaryCard
import com.example.ui.components.SearchableLocationField
import com.example.ui.screens.driver.DateStepperField
import com.example.ui.screens.driver.DriverEmptyCard
import com.example.ui.screens.driver.DriverErrorCard
import com.example.ui.screens.driver.DriverLoadingCard
import com.example.ui.screens.driver.DriverStatusBadge
import com.example.ui.screens.driver.badgeColors
import com.example.ui.screens.driver.formatDateShort
import com.example.ui.screens.driver.formatDzd
import com.example.ui.screens.driver.localizedLabel
import com.example.ui.screens.merchant.localizedLabel
import com.example.ui.screens.merchant.localizedMessage
import com.example.ui.theme.LoadxAccentOrange

@Composable
fun CustomerRequestsSection(
    uiState: CustomerDashboardUiState,
    language: AppLanguage,
    onComputeRoute: (Double?, Double?, Double?, Double?) -> Unit,
    onResetRoute: () -> Unit,
    onUploadPackageImage: (Uri, (String) -> Unit) -> Unit,
    onSaveRequest: (String?, CargoRequestDraft) -> Unit,
    onCancelRequest: (String, String) -> Unit,
    onDeleteRequest: (String) -> Unit,
    onFindDriversForRequest: (String) -> Unit,
    onSendBooking: ((String, String, Vehicle, Operation, Double, Boolean, String) -> Unit)? = null,
    onContactDriver: ((String, String, String, String) -> Unit)? = null,
    onShowValidationError: (String) -> Unit
) {
    var editingRequest by remember { mutableStateOf<Operation?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var detailRequest by remember { mutableStateOf<Operation?>(null) }
    var cancellingRequest by remember { mutableStateOf<Operation?>(null) }
    var compareDetailState by remember { mutableStateOf<Pair<Operation, List<DriverSearchMatch>>?>(null) }
    var quickBookPair by remember { mutableStateOf<Pair<Operation, DriverSearchMatch>?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("customer_requests_section"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.customer_requests_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        editingRequest = null
                        showFormDialog = true
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("customer_add_request_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(stringResource(R.string.customer_request_add))
                }
            }
        }

        when (val result = uiState.customerOperations) {
            StreamResult.Loading -> item { DriverLoadingCard() }
            is StreamResult.Error -> item { DriverErrorCard(result.message) }
            is StreamResult.Data -> {
                val requests = uiState.transportRequests
                if (requests.isEmpty()) {
                    item { DriverEmptyCard(stringResource(R.string.customer_request_empty)) }
                } else {
                    items(requests, key = { it.id }) { req ->
                        CustomerRequestCard(
                            request = req,
                            onViewDetails = { detailRequest = req },
                            onEdit = {
                                editingRequest = req
                                showFormDialog = true
                            },
                            onCancel = { cancellingRequest = req },
                            onDelete = { onDeleteRequest(req.id) },
                            onFindDrivers = { onFindDriversForRequest(req.id) }
                        )
                    }
                }
            }
        }
    }

    if (showFormDialog) {
        CustomerRequestFormDialog(
            initial = editingRequest,
            language = language,
            routeCalculation = uiState.routeCalculation,
            driverProfiles = uiState.driverProfilesList,
            approvedVehicles = uiState.approvedVehiclesList,
            publishedTrips = uiState.publishedTripsList,
            onComputeRoute = onComputeRoute,
            isUploading = uiState.isUploadingFile,
            onUploadImage = onUploadPackageImage,
            onDismiss = {
                onResetRoute()
                showFormDialog = false
            },
            onSave = { draft ->
                onSaveRequest(editingRequest?.id, draft)
                onResetRoute()
                showFormDialog = false
            },
            onValidationError = onShowValidationError
        )
    }

    detailRequest?.let { req ->
        AlertDialog(
            onDismissRequest = { detailRequest = null },
            title = { Text(req.cargoTitle.ifBlank { stringResource(R.string.customer_request_details) }) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "${req.originWilaya} (${req.originCity}) -> ${req.destinationWilaya} (${req.destinationCity})",
                        fontWeight = FontWeight.Bold
                    )
                    Text(req.cargoDescription)
                    Text("${stringResource(R.string.merchant_cargo_pickup_address)}: ${req.pickupAddress}")
                    Text("${stringResource(R.string.merchant_cargo_delivery_address)}: ${req.deliveryAddress}")
                    Text(stringResource(R.string.driver_weight_format, req.weightKg.toInt().toString()))
                    Text(
                        stringResource(
                            R.string.driver_dimensions_format,
                            (req.cargoLengthCm ?: 0.0).toInt().toString(),
                            (req.cargoWidthCm ?: 0.0).toInt().toString(),
                            (req.cargoHeightCm ?: 0.0).toInt().toString()
                        )
                    )
                    Text(stringResource(R.string.merchant_cargo_packages_format, req.packageCount ?: 0))
                    Text("${stringResource(R.string.merchant_cargo_preferred_date)}: ${formatDateShort(req.preferredDateMillis)}")
                    Text("${stringResource(R.string.merchant_cargo_deadline)}: ${formatDateShort(req.deliveryDeadlineMillis)}")
                    Text(
                        stringResource(R.string.driver_price_format, formatDzd(req.agreedCashAmountDzd)),
                        fontWeight = FontWeight.Bold,
                        color = LoadxAccentOrange
                    )
                    if (req.specialInstructions.isNotBlank()) {
                        Text("${stringResource(R.string.merchant_cargo_instructions)}: ${req.specialInstructions}")
                    }
                    OperationRouteDetailsSection(
                        operation = req,
                        allowMapToggle = true,
                        initiallyExpanded = true
                    )
                    if (req.cargoImageUrls.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(req.cargoImageUrls) { url ->
                                AsyncImage(
                                    model = url,
                                    contentDescription = stringResource(R.string.customer_request_details),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                        }
                    }
                    if (req.resolvedStatus() == OperationStatus.REQUESTED) {
                        val detailMatches = remember(
                            req,
                            uiState.driverProfilesList,
                            uiState.approvedVehiclesList,
                            uiState.publishedTripsList
                        ) {
                            SmartMatchingEngine.evaluateCompatibleDriversForCargo(
                                driverProfiles = uiState.driverProfilesList,
                                allVehicles = uiState.approvedVehiclesList,
                                publishedTrips = uiState.publishedTripsList,
                                filter = DriverSearchFilter(),
                                selectedCargo = req
                            )
                        }
                        LiveCompatibleDriversPreviewCard(
                            matches = detailMatches,
                            hasMinimumRouteAndWeight = true,
                            onCompareClick = { compareDetailState = req to detailMatches },
                            onSelectDriverForBooking = { match ->
                                detailRequest = null
                                if (onSendBooking != null) {
                                    quickBookPair = req to match
                                } else {
                                    onFindDriversForRequest(req.id)
                                }
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detailRequest = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_close))
                }
            },
            dismissButton = if (req.driverUid.isNotBlank() && onContactDriver != null) {
                {
                    OutlinedButton(
                        onClick = {
                            onContactDriver(
                                req.driverUid,
                                req.driverName,
                                req.id,
                                "${req.originWilaya} -> ${req.destinationWilaya}"
                            )
                            detailRequest = null
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(stringResource(R.string.merchant_contact_driver))
                    }
                }
            } else {
                null
            }
        )
    }

    compareDetailState?.let { (targetReq, matches) ->
        CompareCompatibleDriversDialog(
            matches = matches,
            onDismiss = { compareDetailState = null },
            onBookDriver = { match ->
                compareDetailState = null
                detailRequest = null
                if (onSendBooking != null) {
                    quickBookPair = targetReq to match
                } else {
                    onFindDriversForRequest(targetReq.id)
                }
            }
        )
    }

    quickBookPair?.let { (targetReq, match) ->
        CustomerSendBookingDialog(
            match = match,
            openRequests = listOf(targetReq),
            defaultRequestId = targetReq.id,
            onDismiss = { quickBookPair = null },
            onSend = { vehicle, requestOp, price, message ->
                onSendBooking?.invoke(
                    match.driverUid,
                    match.driverName,
                    vehicle,
                    requestOp,
                    price,
                    match.isReturnMatch,
                    message
                )
                quickBookPair = null
            }
        )
    }

    cancellingRequest?.let { req ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cancellingRequest = null },
            title = { Text(stringResource(R.string.merchant_cargo_cancel)) },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(stringResource(R.string.driver_cancel_reason)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCancelRequest(req.id, reason)
                        cancellingRequest = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.merchant_cargo_cancel))
                }
            },
            dismissButton = {
                TextButton(onClick = { cancellingRequest = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.admin_action_cancel))
                }
            }
        )
    }
}

@Composable
private fun CustomerRequestCard(
    request: Operation,
    onViewDetails: () -> Unit,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onFindDrivers: () -> Unit
) {
    val status = request.resolvedStatus()
    val (bg, fg) = status.badgeColors()
    val categoryLabel = CargoCategory.fromFirestore(request.cargoCategory).localizedLabel()
    val vehicleCatLabel = VehicleCategory.fromFirestoreOrType(request.requiredVehicleCategory).localizedLabel()

    ElevatedCard(
        onClick = onViewDetails,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = request.cargoTitle.ifBlank { "${request.originWilaya} -> ${request.destinationWilaya}" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${request.originWilaya} -> ${request.destinationWilaya}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                DriverStatusBadge(label = status.firestoreValue, containerColor = bg, contentColor = fg)
            }

            Text(
                text = "$categoryLabel • $vehicleCatLabel • ${stringResource(R.string.driver_weight_format, request.weightKg.toInt().toString())}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "${formatDateShort(request.preferredDateMillis)} -> ${formatDateShort(request.deliveryDeadlineMillis)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = stringResource(R.string.driver_price_format, formatDzd(request.agreedCashAmountDzd)),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = LoadxAccentOrange
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (status == OperationStatus.REQUESTED) {
                    OutlinedButton(onClick = onFindDrivers, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(stringResource(R.string.customer_request_find_return))
                    }
                    TextButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.customer_request_edit), modifier = Modifier.size(18.dp))
                    }
                    TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Rounded.Cancel, contentDescription = stringResource(R.string.merchant_cargo_cancel), modifier = Modifier.size(18.dp))
                    }
                }
                if (status == OperationStatus.REQUESTED || status == OperationStatus.CANCELLED) {
                    TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.merchant_cargo_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomerRequestFormDialog(
    initial: Operation?,
    language: AppLanguage,
    routeCalculation: RouteCalculationResult,
    driverProfiles: List<DriverPublicProfile>,
    approvedVehicles: List<Vehicle>,
    publishedTrips: List<Operation>,
    onComputeRoute: (Double?, Double?, Double?, Double?) -> Unit,
    isUploading: Boolean,
    onUploadImage: (Uri, (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (CargoRequestDraft) -> Unit,
    onValidationError: (String) -> Unit
) {
    var title by remember { mutableStateOf(initial?.cargoTitle.orEmpty()) }
    var description by remember { mutableStateOf(initial?.cargoDescription.orEmpty()) }
    var category by remember {
        mutableStateOf(CargoCategory.fromFirestore(initial?.cargoCategory))
    }
    var originWilaya by remember { mutableStateOf(initial?.originWilaya?.ifBlank { "Algiers" } ?: "Algiers") }
    var originCity by remember { mutableStateOf(initial?.originCity.orEmpty()) }
    var pickupAddress by remember { mutableStateOf(initial?.pickupAddress.orEmpty()) }
    val initPickupCoord = remember(initial) {
        initial?.resolvedPickupCoord() ?: AlgerianWilayas.coordinatesFor(originWilaya)
    }
    var pickupLat by remember { mutableStateOf(initPickupCoord?.latitude) }
    var pickupLng by remember { mutableStateOf(initPickupCoord?.longitude) }

    var destWilaya by remember { mutableStateOf(initial?.destinationWilaya?.ifBlank { "Oran" } ?: "Oran") }
    var destCity by remember { mutableStateOf(initial?.destinationCity.orEmpty()) }
    var deliveryAddress by remember { mutableStateOf(initial?.deliveryAddress.orEmpty()) }
    val initDestCoord = remember(initial) {
        initial?.resolvedDestinationCoord() ?: AlgerianWilayas.coordinatesFor(destWilaya)
    }
    var destLat by remember { mutableStateOf(initDestCoord?.latitude) }
    var destLng by remember { mutableStateOf(initDestCoord?.longitude) }

    var weightText by remember { mutableStateOf(initial?.weightKg?.takeIf { it > 0 }?.toInt()?.toString().orEmpty()) }
    var lengthText by remember { mutableStateOf(initial?.cargoLengthCm?.toInt()?.toString().orEmpty()) }
    var widthText by remember { mutableStateOf(initial?.cargoWidthCm?.toInt()?.toString().orEmpty()) }
    var heightText by remember { mutableStateOf(initial?.cargoHeightCm?.toInt()?.toString().orEmpty()) }
    var packagesText by remember { mutableStateOf(initial?.packageCount?.takeIf { it > 0 }?.toString().orEmpty()) }
    var vehicleCategory by remember {
        mutableStateOf(VehicleCategory.fromFirestoreOrType(initial?.requiredVehicleCategory))
    }
    var prefDateMillis by remember {
        mutableStateOf(initial?.preferredDateMillis ?: (System.currentTimeMillis() + 86_400_000L))
    }
    var deadlineMillis by remember {
        mutableStateOf(initial?.deliveryDeadlineMillis ?: (System.currentTimeMillis() + 259_200_000L))
    }
    var priceText by remember { mutableStateOf(initial?.agreedCashAmountDzd?.takeIf { it > 0 }?.toInt()?.toString().orEmpty()) }
    var instructions by remember { mutableStateOf(initial?.specialInstructions.orEmpty()) }
    val imageUrls = remember { mutableStateListOf<String>().apply { addAll(initial?.cargoImageUrls.orEmpty()) } }

    var validationErr by remember { mutableStateOf<CargoValidationError?>(null) }
    val errText = validationErr?.localizedMessage()
    var showLiveCompareDialog by remember { mutableStateOf(false) }

    val parsedWeight = weightText.toDoubleOrNull() ?: 0.0
    val hasMinPreviewInput = originWilaya.isNotBlank() && destWilaya.isNotBlank() && parsedWeight > 0.0
    val livePreviewMatches = remember(
        originWilaya, destWilaya, pickupLat, pickupLng, destLat, destLng,
        parsedWeight, lengthText, widthText, heightText, category, vehicleCategory,
        prefDateMillis, deadlineMillis, driverProfiles, approvedVehicles, publishedTrips
    ) {
        if (!hasMinPreviewInput) {
            emptyList()
        } else {
            val previewDraft = CargoRequestDraft(
                cargoTitle = title,
                cargoDescription = description,
                cargoCategory = category,
                originWilaya = originWilaya,
                originCity = originCity,
                pickupAddress = pickupAddress,
                destinationWilaya = destWilaya,
                destinationCity = destCity,
                deliveryAddress = deliveryAddress,
                weightKg = parsedWeight,
                lengthCm = lengthText.toDoubleOrNull() ?: 0.0,
                widthCm = widthText.toDoubleOrNull() ?: 0.0,
                heightCm = heightText.toDoubleOrNull() ?: 0.0,
                packageCount = packagesText.toIntOrNull() ?: 1,
                requiredVehicleCategory = vehicleCategory,
                preferredDateMillis = prefDateMillis,
                deliveryDeadlineMillis = deadlineMillis,
                agreedCashAmountDzd = priceText.toDoubleOrNull() ?: 0.0,
                pickupLatitude = pickupLat,
                pickupLongitude = pickupLng,
                destinationLatitude = destLat,
                destinationLongitude = destLng
            )
            SmartMatchingEngine.evaluateDraftDrivers(
                draft = previewDraft,
                driverProfiles = driverProfiles,
                approvedVehicles = approvedVehicles,
                publishedTrips = publishedTrips
            )
        }
    }

    LaunchedEffect(pickupLat, pickupLng, destLat, destLng) {
        if (pickupLat != null && pickupLng != null && destLat != null && destLng != null) {
            onComputeRoute(pickupLat, pickupLng, destLat, destLng)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            onUploadImage(uri) { url -> imageUrls.add(url) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (initial == null) R.string.customer_request_add else R.string.customer_request_edit)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.customer_request_field_title)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.customer_request_field_desc)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(stringResource(R.string.merchant_cargo_field_category), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CargoCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.localizedLabel()) }
                        )
                    }
                }
                SearchableLocationField(
                    label = stringResource(R.string.driver_trip_departure_city),
                    selection = LocationPointSelection(
                        wilaya = originWilaya,
                        city = originCity,
                        address = pickupAddress,
                        latitude = pickupLat,
                        longitude = pickupLng
                    ),
                    language = language,
                    isPickup = true,
                    onSelectionChanged = { picked ->
                        originWilaya = picked.wilaya
                        if (picked.city.isNotBlank()) originCity = picked.city
                        if (picked.address.isNotBlank()) pickupAddress = picked.address
                        pickupLat = picked.latitude
                        pickupLng = picked.longitude
                    },
                    testTagPrefix = "customer_req_pickup"
                )
                OutlinedTextField(
                    value = originCity,
                    onValueChange = { originCity = it },
                    label = { Text(stringResource(R.string.merchant_cargo_origin_city)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pickupAddress,
                    onValueChange = { pickupAddress = it },
                    label = { Text(stringResource(R.string.merchant_cargo_pickup_address)) },
                    modifier = Modifier.fillMaxWidth()
                )
                SearchableLocationField(
                    label = stringResource(R.string.driver_trip_destination_city),
                    selection = LocationPointSelection(
                        wilaya = destWilaya,
                        city = destCity,
                        address = deliveryAddress,
                        latitude = destLat,
                        longitude = destLng
                    ),
                    language = language,
                    isPickup = false,
                    onSelectionChanged = { picked ->
                        destWilaya = picked.wilaya
                        if (picked.city.isNotBlank()) destCity = picked.city
                        if (picked.address.isNotBlank()) deliveryAddress = picked.address
                        destLat = picked.latitude
                        destLng = picked.longitude
                    },
                    testTagPrefix = "customer_req_dest"
                )
                OutlinedTextField(
                    value = destCity,
                    onValueChange = { destCity = it },
                    label = { Text(stringResource(R.string.merchant_cargo_dest_city)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = deliveryAddress,
                    onValueChange = { deliveryAddress = it },
                    label = { Text(stringResource(R.string.merchant_cargo_delivery_address)) },
                    modifier = Modifier.fillMaxWidth()
                )
                RouteSummaryCard(
                    routeResult = routeCalculation,
                    pickupCoord = LocationPointSelection(latitude = pickupLat, longitude = pickupLng).asCoordOrNull(),
                    destinationCoord = LocationPointSelection(latitude = destLat, longitude = destLng).asCoordOrNull(),
                    onRetry = { onComputeRoute(pickupLat, pickupLng, destLat, destLng) }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { weightText = it },
                        label = { Text(stringResource(R.string.merchant_cargo_weight_kg)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = packagesText,
                        onValueChange = { packagesText = it },
                        label = { Text(stringResource(R.string.merchant_cargo_packages)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = lengthText,
                        onValueChange = { lengthText = it },
                        label = { Text(stringResource(R.string.merchant_cargo_length_cm)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = widthText,
                        onValueChange = { widthText = it },
                        label = { Text(stringResource(R.string.merchant_cargo_width_cm)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = heightText,
                        onValueChange = { heightText = it },
                        label = { Text(stringResource(R.string.merchant_cargo_height_cm)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(stringResource(R.string.merchant_cargo_vehicle_req), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    VehicleCategory.entries.forEach { vCat ->
                        FilterChip(
                            selected = vehicleCategory == vCat,
                            onClick = { vehicleCategory = vCat },
                            label = { Text(vCat.localizedLabel()) }
                        )
                    }
                }
                DateStepperField(
                    label = stringResource(R.string.merchant_cargo_preferred_date),
                    dateMillis = prefDateMillis,
                    onChange = { prefDateMillis = it }
                )
                DateStepperField(
                    label = stringResource(R.string.merchant_cargo_deadline),
                    dateMillis = deadlineMillis,
                    onChange = { deadlineMillis = it }
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text(stringResource(R.string.customer_request_budget_dzd)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text(stringResource(R.string.merchant_cargo_instructions)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !isUploading,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("${stringResource(R.string.customer_request_add_photo)} (${imageUrls.size})")
                }
                if (imageUrls.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(imageUrls) { url ->
                            AsyncImage(
                                model = url,
                                contentDescription = stringResource(R.string.customer_request_add_photo),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                    }
                }
                LiveCompatibleDriversPreviewCard(
                    matches = livePreviewMatches,
                    hasMinimumRouteAndWeight = hasMinPreviewInput,
                    onCompareClick = { showLiveCompareDialog = true }
                )
                if (errText != null) {
                    Text(errText, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val computed = routeCalculation as? RouteCalculationResult.Success
                    val draft = CargoRequestDraft(
                        cargoTitle = title,
                        cargoDescription = description,
                        cargoCategory = category,
                        originWilaya = originWilaya,
                        originCity = originCity,
                        pickupAddress = pickupAddress,
                        destinationWilaya = destWilaya,
                        destinationCity = destCity,
                        deliveryAddress = deliveryAddress,
                        weightKg = weightText.toDoubleOrNull() ?: 0.0,
                        lengthCm = lengthText.toDoubleOrNull() ?: 0.0,
                        widthCm = widthText.toDoubleOrNull() ?: 0.0,
                        heightCm = heightText.toDoubleOrNull() ?: 0.0,
                        packageCount = packagesText.toIntOrNull() ?: 0,
                        requiredVehicleCategory = vehicleCategory,
                        preferredDateMillis = prefDateMillis,
                        deliveryDeadlineMillis = deadlineMillis,
                        agreedCashAmountDzd = priceText.toDoubleOrNull() ?: 0.0,
                        specialInstructions = instructions,
                        cargoImageUrls = imageUrls.toList(),
                        pickupLatitude = pickupLat,
                        pickupLongitude = pickupLng,
                        destinationLatitude = destLat,
                        destinationLongitude = destLng,
                        estimatedDistanceKm = computed?.distanceKm,
                        estimatedDurationMinutes = computed?.durationMinutes,
                        encodedPolyline = computed?.encodedPolyline.orEmpty()
                    )
                    val err = CargoRequestValidator.validate(draft)
                    if (err != null) {
                        validationErr = err
                        onValidationError(draft.cargoTitle.ifBlank { err.name })
                    } else {
                        onSave(draft)
                    }
                },
                enabled = !isUploading,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.admin_action_cancel))
            }
        }
    )

    if (showLiveCompareDialog) {
        CompareCompatibleDriversDialog(
            matches = livePreviewMatches,
            onDismiss = { showLiveCompareDialog = false }
        )
    }
}
