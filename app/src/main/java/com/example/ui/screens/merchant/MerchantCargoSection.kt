package com.example.ui.screens.merchant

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
import com.example.ui.theme.LoadxAccentOrange

@Composable
fun MerchantCargoSection(
    uiState: MerchantDashboardUiState,
    language: AppLanguage,
    onComputeRoute: (Double?, Double?, Double?, Double?) -> Unit,
    onResetRoute: () -> Unit,
    onUploadCargoImage: (Uri, (String) -> Unit) -> Unit,
    onSaveCargo: (String?, CargoRequestDraft) -> Unit,
    onCancelCargo: (String, String) -> Unit,
    onDeleteCargo: (String) -> Unit,
    onFindDriversForCargo: (String) -> Unit,
    onSendBooking: ((String, String, Vehicle, Operation, Double, Boolean, String) -> Unit)? = null,
    onContactDriver: ((String, String, String, String) -> Unit)? = null,
    onShowValidationError: (String) -> Unit
) {
    var editingCargo by remember { mutableStateOf<Operation?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var detailCargo by remember { mutableStateOf<Operation?>(null) }
    var cancellingCargo by remember { mutableStateOf<Operation?>(null) }
    var compareDetailState by remember { mutableStateOf<Pair<Operation, List<DriverSearchMatch>>?>(null) }
    var quickBookPair by remember { mutableStateOf<Pair<Operation, DriverSearchMatch>?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("merchant_cargo_section"),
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
                    text = stringResource(R.string.merchant_cargo_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = {
                        editingCargo = null
                        showFormDialog = true
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("merchant_add_cargo_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(stringResource(R.string.merchant_cargo_add))
                }
            }
        }

        when (val result = uiState.merchantOperations) {
            StreamResult.Loading -> item { DriverLoadingCard() }
            is StreamResult.Error -> item { DriverErrorCard(result.message) }
            is StreamResult.Data -> {
                val requests = uiState.cargoRequests
                if (requests.isEmpty()) {
                    item { DriverEmptyCard(stringResource(R.string.merchant_cargo_empty)) }
                } else {
                    items(requests, key = { it.id }) { cargo ->
                        CargoRequestCard(
                            cargo = cargo,
                            onViewDetails = { detailCargo = cargo },
                            onEdit = {
                                editingCargo = cargo
                                showFormDialog = true
                            },
                            onCancel = { cancellingCargo = cargo },
                            onDelete = { onDeleteCargo(cargo.id) },
                            onFindDrivers = { onFindDriversForCargo(cargo.id) }
                        )
                    }
                }
            }
        }
    }

    if (showFormDialog) {
        CargoFormDialog(
            initial = editingCargo,
            language = language,
            routeCalculation = uiState.routeCalculation,
            driverProfiles = uiState.driverProfilesList,
            approvedVehicles = uiState.approvedVehiclesList,
            publishedTrips = uiState.publishedTripsList,
            onComputeRoute = onComputeRoute,
            isUploading = uiState.isUploadingFile,
            onUploadImage = onUploadCargoImage,
            onDismiss = {
                onResetRoute()
                showFormDialog = false
            },
            onSave = { draft ->
                onSaveCargo(editingCargo?.id, draft)
                onResetRoute()
                showFormDialog = false
            },
            onValidationError = onShowValidationError
        )
    }

    detailCargo?.let { cargo ->
        AlertDialog(
            onDismissRequest = { detailCargo = null },
            title = { Text(cargo.cargoTitle.ifBlank { stringResource(R.string.merchant_cargo_details) }) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("${cargo.originWilaya} (${cargo.originCity}) -> ${cargo.destinationWilaya} (${cargo.destinationCity})", fontWeight = FontWeight.Bold)
                    Text(cargo.cargoDescription)
                    Text("${stringResource(R.string.merchant_cargo_pickup_address)}: ${cargo.pickupAddress}")
                    Text("${stringResource(R.string.merchant_cargo_delivery_address)}: ${cargo.deliveryAddress}")
                    Text(stringResource(R.string.driver_weight_format, cargo.weightKg.toInt().toString()))
                    Text(
                        stringResource(
                            R.string.driver_dimensions_format,
                            (cargo.cargoLengthCm ?: 0.0).toInt().toString(),
                            (cargo.cargoWidthCm ?: 0.0).toInt().toString(),
                            (cargo.cargoHeightCm ?: 0.0).toInt().toString()
                        )
                    )
                    Text(stringResource(R.string.merchant_cargo_packages_format, cargo.packageCount ?: 0))
                    Text("${stringResource(R.string.merchant_cargo_preferred_date)}: ${formatDateShort(cargo.preferredDateMillis)}")
                    Text("${stringResource(R.string.merchant_cargo_deadline)}: ${formatDateShort(cargo.deliveryDeadlineMillis)}")
                    Text(
                        stringResource(R.string.driver_price_format, formatDzd(cargo.agreedCashAmountDzd)),
                        fontWeight = FontWeight.Bold,
                        color = LoadxAccentOrange
                    )
                    if (cargo.specialInstructions.isNotBlank()) {
                        Text("${stringResource(R.string.merchant_cargo_instructions)}: ${cargo.specialInstructions}")
                    }
                    OperationRouteDetailsSection(
                        operation = cargo,
                        allowMapToggle = true,
                        initiallyExpanded = true
                    )
                    if (cargo.cargoImageUrls.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(cargo.cargoImageUrls) { url ->
                                AsyncImage(
                                    model = url,
                                    contentDescription = stringResource(R.string.merchant_cargo_details),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                        }
                    }
                    if (cargo.resolvedStatus() == OperationStatus.REQUESTED) {
                        val detailMatches = remember(
                            cargo,
                            uiState.driverProfilesList,
                            uiState.approvedVehiclesList,
                            uiState.publishedTripsList
                        ) {
                            SmartMatchingEngine.evaluateCompatibleDriversForCargo(
                                driverProfiles = uiState.driverProfilesList,
                                allVehicles = uiState.approvedVehiclesList,
                                publishedTrips = uiState.publishedTripsList,
                                filter = DriverSearchFilter(),
                                selectedCargo = cargo
                            )
                        }
                        LiveCompatibleDriversPreviewCard(
                            matches = detailMatches,
                            hasMinimumRouteAndWeight = true,
                            onCompareClick = { compareDetailState = cargo to detailMatches },
                            onSelectDriverForBooking = { match ->
                                detailCargo = null
                                if (onSendBooking != null) {
                                    quickBookPair = cargo to match
                                } else {
                                    onFindDriversForCargo(cargo.id)
                                }
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detailCargo = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_close))
                }
            },
            dismissButton = if (cargo.driverUid.isNotBlank() && onContactDriver != null) {
                {
                    OutlinedButton(
                        onClick = {
                            onContactDriver(
                                cargo.driverUid,
                                cargo.driverName,
                                cargo.id,
                                "${cargo.originWilaya} -> ${cargo.destinationWilaya}"
                            )
                            detailCargo = null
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

    compareDetailState?.let { (targetCargo, matches) ->
        CompareCompatibleDriversDialog(
            matches = matches,
            onDismiss = { compareDetailState = null },
            onBookDriver = { match ->
                compareDetailState = null
                detailCargo = null
                if (onSendBooking != null) {
                    quickBookPair = targetCargo to match
                } else {
                    onFindDriversForCargo(targetCargo.id)
                }
            }
        )
    }

    quickBookPair?.let { (targetCargo, match) ->
        SendBookingDialog(
            match = match,
            openCargos = listOf(targetCargo),
            defaultCargoId = targetCargo.id,
            onDismiss = { quickBookPair = null },
            onSend = { vehicle, cargo, price, message ->
                onSendBooking?.invoke(
                    match.driverUid,
                    match.driverName,
                    vehicle,
                    cargo,
                    price,
                    match.isReturnMatch,
                    message
                )
                quickBookPair = null
            }
        )
    }

    cancellingCargo?.let { cargo ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cancellingCargo = null },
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
                        onCancelCargo(cargo.id, reason)
                        cancellingCargo = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.merchant_cargo_cancel))
                }
            },
            dismissButton = {
                TextButton(onClick = { cancellingCargo = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.admin_action_cancel))
                }
            }
        )
    }
}

@Composable
private fun CargoRequestCard(
    cargo: Operation,
    onViewDetails: () -> Unit,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onFindDrivers: () -> Unit
) {
    val status = cargo.resolvedStatus()
    val (bg, fg) = status.badgeColors()
    val categoryLabel = CargoCategory.fromFirestore(cargo.cargoCategory).localizedLabel()
    val vehicleCatLabel = VehicleCategory.fromFirestoreOrType(cargo.requiredVehicleCategory).localizedLabel()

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
                        text = cargo.cargoTitle.ifBlank { "${cargo.originWilaya} -> ${cargo.destinationWilaya}" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${cargo.originWilaya} -> ${cargo.destinationWilaya}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                DriverStatusBadge(label = status.firestoreValue, containerColor = bg, contentColor = fg)
            }

            Text(
                text = "$categoryLabel • $vehicleCatLabel • ${stringResource(R.string.driver_weight_format, cargo.weightKg.toInt().toString())}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = stringResource(R.string.driver_price_format, formatDzd(cargo.agreedCashAmountDzd)),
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
                        Text(stringResource(R.string.merchant_cargo_find_return))
                    }
                    TextButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
                if (status == OperationStatus.REQUESTED || status == OperationStatus.CANCELLED) {
                    TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.merchant_cargo_delete), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CargoFormDialog(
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

    var validationErr by remember { mutableStateOf<com.example.core.model.CargoValidationError?>(null) }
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
                stringResource(if (initial == null) R.string.merchant_cargo_add else R.string.merchant_cargo_edit)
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
                    label = { Text(stringResource(R.string.merchant_cargo_field_title)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.merchant_cargo_field_desc)) },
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
                    testTagPrefix = "merchant_cargo_pickup"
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
                    testTagPrefix = "merchant_cargo_dest"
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
                    label = { Text(stringResource(R.string.merchant_cargo_price_dzd)) },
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
                    Text("${stringResource(R.string.merchant_cargo_add_photo)} (${imageUrls.size})")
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
