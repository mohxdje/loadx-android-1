package com.example.ui.screens.driver

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.model.Vehicle
import com.example.core.model.VehicleAvailabilityStatus
import com.example.core.model.VehicleCategory
import com.example.core.model.VehicleStatus
import com.example.data.StreamResult
import com.example.ui.theme.LoadxAccentOrange

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverVehiclesSection(
    uiState: DriverDashboardUiState,
    onUploadPhoto: (Uri, (String) -> Unit) -> Unit,
    onSaveVehicle: (
        editingVehicleId: String?,
        category: VehicleCategory,
        brandModel: String,
        plateNumber: String,
        registrationInfo: String,
        year: Int,
        maxCapacityKg: Double,
        availableCapacityKg: Double,
        availabilityStatus: VehicleAvailabilityStatus,
        imageUrls: List<String>
    ) -> Unit,
    onUpdateOperationalStatus: (Vehicle, Double, VehicleAvailabilityStatus) -> Unit,
    onDeleteVehicle: (String) -> Unit
) {
    var showFormDialog by remember { mutableStateOf(false) }
    var editingVehicle by remember { mutableStateOf<Vehicle?>(null) }
    var pendingDeleteVehicle by remember { mutableStateOf<Vehicle?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("driver_vehicles_section"),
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
                    text = stringResource(R.string.driver_vehicles_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = {
                        editingVehicle = null
                        showFormDialog = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("driver_add_vehicle_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.driver_add_vehicle))
                }
            }
        }

        when (val result = uiState.vehicles) {
            StreamResult.Loading -> item { DriverLoadingCard() }
            is StreamResult.Error -> item { DriverErrorCard(result.message) }
            is StreamResult.Data -> {
                if (result.items.isEmpty()) {
                    item { DriverEmptyCard(stringResource(R.string.driver_vehicles_empty)) }
                } else {
                    items(result.items, key = { it.id }) { vehicle ->
                        val (statusBg, statusFg) = vehicle.resolvedStatus().badgeColors()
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
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DirectionsCar,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = vehicle.brandModel,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${vehicle.resolvedCategory().localizedLabel()} • ${vehicle.plateNumber}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    DriverStatusBadge(
                                        label = vehicle.resolvedStatus().name,
                                        containerColor = statusBg,
                                        contentColor = statusFg
                                    )
                                }

                                if (vehicle.registrationInfo.isNotBlank()) {
                                    Text(
                                        text = vehicle.registrationInfo,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Text(
                                    text = stringResource(
                                        R.string.driver_capacity_format,
                                        formatDzd(vehicle.resolvedAvailableCapacityKg()),
                                        formatDzd(vehicle.resolvedMaxCapacityKg())
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                if (vehicle.imageUrls.isNotEmpty()) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(vehicle.imageUrls) { url ->
                                            AsyncImage(
                                                model = url,
                                                contentDescription = vehicle.brandModel,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(width = 112.dp, height = 76.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                            )
                                        }
                                    }
                                }

                                if (vehicle.rejectionReason.isNotBlank()) {
                                    Text(
                                        text = vehicle.rejectionReason,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                if (vehicle.resolvedStatus() != VehicleStatus.SUSPENDED) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        VehicleAvailabilityStatus.entries.forEach { avail ->
                                            FilterChip(
                                                selected = vehicle.resolvedAvailability() == avail,
                                                onClick = {
                                                    onUpdateOperationalStatus(
                                                        vehicle,
                                                        vehicle.resolvedAvailableCapacityKg(),
                                                        avail
                                                    )
                                                },
                                                label = { Text(avail.localizedLabel()) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    if (vehicle.resolvedStatus() != VehicleStatus.SUSPENDED) {
                                        TextButton(
                                            onClick = {
                                                editingVehicle = vehicle
                                                showFormDialog = true
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.driver_edit_vehicle))
                                        }
                                    }
                                    TextButton(
                                        onClick = { pendingDeleteVehicle = vehicle },
                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.driver_delete_vehicle))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFormDialog) {
        VehicleFormDialog(
            initial = editingVehicle,
            isUploadingPhoto = uiState.isUploadingPhoto,
            onUploadPhoto = onUploadPhoto,
            onDismiss = { showFormDialog = false },
            onSave = { cat, model, plate, regInfo, year, maxCap, availCap, availStatus, imgs ->
                onSaveVehicle(
                    editingVehicle?.id,
                    cat,
                    model,
                    plate,
                    regInfo,
                    year,
                    maxCap,
                    availCap,
                    availStatus,
                    imgs
                )
                showFormDialog = false
            }
        )
    }

    pendingDeleteVehicle?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteVehicle = null },
            title = { Text(stringResource(R.string.driver_delete_vehicle)) },
            text = { Text("${target.brandModel} (${target.plateNumber})\n${stringResource(R.string.driver_delete_vehicle_confirm)}") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteVehicle(target.id)
                        pendingDeleteVehicle = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.driver_delete_vehicle))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteVehicle = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.admin_action_cancel))
                }
            }
        )
    }
}

@Composable
private fun VehicleFormDialog(
    initial: Vehicle?,
    isUploadingPhoto: Boolean,
    onUploadPhoto: (Uri, (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        category: VehicleCategory,
        brandModel: String,
        plateNumber: String,
        registrationInfo: String,
        year: Int,
        maxCapacityKg: Double,
        availableCapacityKg: Double,
        availabilityStatus: VehicleAvailabilityStatus,
        imageUrls: List<String>
    ) -> Unit
) {
    var category by remember { mutableStateOf(initial?.resolvedCategory() ?: VehicleCategory.RENAULT_MASTER) }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    var brandModel by remember { mutableStateOf(initial?.brandModel.orEmpty()) }
    var plateNumber by remember { mutableStateOf(initial?.plateNumber.orEmpty()) }
    var registrationInfo by remember { mutableStateOf(initial?.registrationInfo.orEmpty()) }
    var yearText by remember { mutableStateOf((initial?.year?.takeIf { it > 0 } ?: 2022).toString()) }
    var maxCapacityText by remember { mutableStateOf((initial?.resolvedMaxCapacityKg()?.takeIf { it > 0 } ?: 1500.0).toLong().toString()) }
    var availCapacityText by remember { mutableStateOf((initial?.resolvedAvailableCapacityKg()?.takeIf { it > 0 } ?: 1500.0).toLong().toString()) }
    var availability by remember { mutableStateOf(initial?.resolvedAvailability() ?: VehicleAvailabilityStatus.AVAILABLE) }
    val imageUrls = remember { mutableStateListOf<String>().apply { addAll(initial?.imageUrls.orEmpty()) } }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUploadPhoto(uri) { downloadUrl ->
                imageUrls.add(downloadUrl)
            }
        }
    }

    val maxCap = maxCapacityText.toDoubleOrNull() ?: 0.0
    val availCap = (availCapacityText.toDoubleOrNull() ?: maxCap).coerceIn(0.0, maxCap.coerceAtLeast(0.0))
    val isValid = brandModel.trim().length >= 2 && plateNumber.trim().length >= 3 && maxCap > 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (initial == null) R.string.driver_add_vehicle else R.string.driver_edit_vehicle
                )
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (initial != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = LoadxAccentOrange.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, LoadxAccentOrange.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = stringResource(R.string.driver_vehicle_edit_resets_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = LoadxAccentOrange,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Box {
                    OutlinedButton(
                        onClick = { categoryMenuOpen = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.driver_vehicle_category),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(category.localizedLabel(), fontWeight = FontWeight.SemiBold)
                        }
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = categoryMenuOpen,
                        onDismissRequest = { categoryMenuOpen = false }
                    ) {
                        VehicleCategory.entries.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.localizedLabel()) },
                                onClick = {
                                    category = cat
                                    categoryMenuOpen = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = brandModel,
                    onValueChange = { brandModel = it },
                    label = { Text(stringResource(R.string.driver_vehicle_brand_model)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = plateNumber,
                    onValueChange = { plateNumber = it },
                    label = { Text(stringResource(R.string.driver_vehicle_plate)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = registrationInfo,
                    onValueChange = { registrationInfo = it },
                    label = { Text(stringResource(R.string.driver_vehicle_registration_info)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = yearText,
                        onValueChange = { yearText = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text(stringResource(R.string.driver_vehicle_year)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxCapacityText,
                        onValueChange = { maxCapacityText = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text(stringResource(R.string.driver_vehicle_max_capacity)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = availCapacityText,
                    onValueChange = { availCapacityText = it.filter { ch -> ch.isDigit() }.take(6) },
                    label = { Text(stringResource(R.string.driver_vehicle_avail_capacity)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = stringResource(R.string.driver_vehicle_photos),
                    style = MaterialTheme.typography.labelLarge
                )
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isUploadingPhoto,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    if (isUploadingPhoto) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.driver_uploading_photo))
                    } else {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.driver_upload_photo))
                    }
                }

                if (imageUrls.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(imageUrls) { url ->
                            Box {
                                AsyncImage(
                                    model = url,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                IconButton(
                                    onClick = { imageUrls.remove(url) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        category,
                        brandModel,
                        plateNumber,
                        registrationInfo,
                        yearText.toIntOrNull() ?: 2022,
                        maxCap,
                        availCap,
                        availability,
                        imageUrls.toList()
                    )
                },
                enabled = isValid && !isUploadingPhoto,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.driver_edit_profile).takeIf { initial != null } ?: stringResource(R.string.driver_add_vehicle))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.admin_action_cancel))
            }
        }
    )
}
