package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.core.model.AlgerianWilaya
import com.example.core.model.AlgerianWilayas
import com.example.core.model.AppLanguage
import com.example.core.model.CoordinateValidator
import com.example.core.model.GeoPointCoord
import com.example.core.model.LocationPointSelection
import com.example.core.model.LocationSelectionMethod
import com.example.core.model.MapsConfigHelper
import com.example.core.model.Operation
import com.example.core.model.PolylineDecoder
import com.example.core.model.RouteCalculationResult
import com.example.core.model.RouteUnavailableReason
import com.example.ui.theme.LoadxAccentOrange
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import java.util.Locale

@Composable
fun formatRouteDuration(minutes: Int): String {
    val safeMin = minutes.coerceAtLeast(1)
    return if (safeMin >= 60) {
        stringResource(R.string.route_duration_hr_min_format, safeMin / 60, safeMin % 60)
    } else {
        stringResource(R.string.route_duration_min_format, safeMin)
    }
}

@Composable
fun SearchableLocationField(
    label: String,
    selection: LocationPointSelection,
    language: AppLanguage,
    isPickup: Boolean,
    onSelectionChanged: (LocationPointSelection) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "loc_field"
) {
    var showWilayaDialog by remember { mutableStateOf(false) }
    var showMapPicker by remember { mutableStateOf(false) }

    val matchedWilaya = remember(selection.wilaya) {
        AlgerianWilayas.findByName(selection.wilaya)
    }
    val wilayaDisplay = matchedWilaya?.displayName(language)
        ?: selection.wilaya.ifBlank { stringResource(R.string.loc_tap_to_search) }
    val coordLabel = CoordinateValidator.formatCoordinates(selection.latitude, selection.longitude)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showWilayaDialog = true }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("${testTagPrefix}_wilaya_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = label,
                        tint = if (isPickup) MaterialTheme.colorScheme.primary else LoadxAccentOrange,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = wilayaDisplay,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                TextButton(
                    onClick = { showMapPicker = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${testTagPrefix}_map_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddLocationAlt,
                        contentDescription = stringResource(R.string.loc_pick_on_map),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(stringResource(R.string.loc_pick_on_map))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (coordLabel != null) {
                        stringResource(
                            R.string.loc_selected_coords_format,
                            selection.latitude ?: 0.0,
                            selection.longitude ?: 0.0
                        )
                    } else {
                        stringResource(R.string.loc_coords_none)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (coordLabel != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }

    if (showWilayaDialog) {
        SearchableWilayaPickerDialog(
            title = label,
            selectedWilayaName = selection.wilaya,
            language = language,
            onDismiss = { showWilayaDialog = false },
            onSelect = { wilaya ->
                val hub = wilaya.cities(language).firstOrNull().orEmpty()
                onSelectionChanged(
                    selection.copy(
                        wilaya = wilaya.englishName,
                        city = selection.city.ifBlank { hub },
                        latitude = wilaya.latitude,
                        longitude = wilaya.longitude,
                        selectionMethod = LocationSelectionMethod.WILAYA_PICKER
                    )
                )
                showWilayaDialog = false
            }
        )
    }

    if (showMapPicker) {
        MapLocationPickerDialog(
            title = stringResource(
                if (isPickup) R.string.loc_map_picker_pickup_title else R.string.loc_map_picker_dest_title
            ),
            initialSelection = selection,
            language = language,
            isPickup = isPickup,
            onDismiss = { showMapPicker = false },
            onConfirm = { picked ->
                onSelectionChanged(picked)
                showMapPicker = false
            }
        )
    }
}

@Composable
fun SearchableWilayaPickerDialog(
    title: String,
    selectedWilayaName: String,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSelect: (AlgerianWilaya) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) { searchAlgerianWilayas(query) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title.ifBlank { stringResource(R.string.loc_select_wilaya_title) }) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.loc_search_wilaya_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wilaya_search_input")
                )

                if (filtered.isEmpty()) {
                    Text(
                        text = stringResource(R.string.loc_no_matching_wilayas),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filtered, key = { it.code }) { wilaya ->
                            val isSelected = AlgerianWilayas.normalize(selectedWilayaName)
                                .equals(wilaya.englishName, ignoreCase = true)
                            val hubs = wilaya.cities(language).joinToString(" • ")
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelect(wilaya) }
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(
                                        text = wilaya.displayName(language),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    if (hubs.isNotBlank()) {
                                        Text(
                                            text = hubs,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

private fun searchAlgerianWilayas(query: String): List<AlgerianWilaya> =
    AlgerianWilayas.search(query)

@Composable
fun LoadxInteractiveRouteMap(
    pickupCoord: GeoPointCoord?,
    destinationCoord: GeoPointCoord?,
    polylinePoints: List<GeoPointCoord> = emptyList(),
    driverCoord: GeoPointCoord? = null,
    pickupLabel: String = stringResource(R.string.loc_pickup_pin),
    destinationLabel: String = stringResource(R.string.loc_dest_pin),
    driverLabel: String = stringResource(R.string.loc_driver_pin),
    selectablePinCoord: GeoPointCoord? = null,
    selectablePinIsPickup: Boolean = true,
    onMapTap: ((GeoPointCoord) -> Unit)? = null,
    mapHeight: Dp = 220.dp,
    modifier: Modifier = Modifier
) {
    val mapsConfigured = remember { MapsConfigHelper.isMapsApiKeyConfigured() }

    if (!mapsConfigured) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .testTag("loadx_map_unconfigured_banner"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Map,
                        contentDescription = stringResource(R.string.map_route_overview_title),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.map_interactive_unavailable_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = stringResource(R.string.map_interactive_unavailable_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (pickupCoord != null || destinationCoord != null || driverCoord != null) {
                    HorizontalDivider()
                    pickupCoord?.let {
                        Text(
                            text = "${stringResource(R.string.loc_pickup_pin)}: ${
                                CoordinateValidator.formatCoordinates(it.latitude, it.longitude) ?: "—"
                            }",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    destinationCoord?.let {
                        Text(
                            text = "${stringResource(R.string.loc_dest_pin)}: ${
                                CoordinateValidator.formatCoordinates(it.latitude, it.longitude) ?: "—"
                            }",
                            style = MaterialTheme.typography.labelSmall,
                            color = LoadxAccentOrange
                        )
                    }
                    driverCoord?.let {
                        Text(
                            text = stringResource(
                                R.string.loc_driver_shared_pos_format,
                                CoordinateValidator.formatCoordinates(it.latitude, it.longitude) ?: "—"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }
        return
    }

    val algeriaDefault = remember {
        LatLng(CoordinateValidator.ALGERIA_CENTER_LAT, CoordinateValidator.ALGERIA_CENTER_LNG)
    }
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(algeriaDefault, 5.2f)
    }

    val allBoundsCoords = remember(pickupCoord, destinationCoord, driverCoord, selectablePinCoord, polylinePoints) {
        buildList {
            pickupCoord?.let { add(LatLng(it.latitude, it.longitude)) }
            destinationCoord?.let { add(LatLng(it.latitude, it.longitude)) }
            driverCoord?.let { add(LatLng(it.latitude, it.longitude)) }
            selectablePinCoord?.let { add(LatLng(it.latitude, it.longitude)) }
            polylinePoints.forEach { add(LatLng(it.latitude, it.longitude)) }
        }
    }

    LaunchedEffect(allBoundsCoords) {
        when {
            allBoundsCoords.size >= 2 -> {
                val builder = LatLngBounds.Builder()
                allBoundsCoords.forEach { builder.include(it) }
                runCatching {
                    cameraPositionState.move(
                        CameraUpdateFactory.newLatLngBounds(builder.build(), 72)
                    )
                }
            }
            allBoundsCoords.size == 1 -> {
                runCatching {
                    cameraPositionState.move(
                        CameraUpdateFactory.newLatLngZoom(allBoundsCoords.first(), 10.5f)
                    )
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(mapHeight)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
            .testTag("loadx_google_map")
    ) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = MapProperties(
                mapType = MapType.NORMAL,
                isMyLocationEnabled = false
            ),
            uiSettings = MapUiSettings(
                zoomControlsEnabled = true,
                compassEnabled = true,
                myLocationButtonEnabled = false,
                mapToolbarEnabled = false
            ),
            onMapClick = { latLng ->
                onMapTap?.invoke(GeoPointCoord(latLng.latitude, latLng.longitude))
            }
        ) {
            if (selectablePinCoord != null) {
                val state = remember(selectablePinCoord) {
                    MarkerState(position = LatLng(selectablePinCoord.latitude, selectablePinCoord.longitude))
                }
                Marker(
                    state = state,
                    title = if (selectablePinIsPickup) pickupLabel else destinationLabel,
                    icon = BitmapDescriptorFactory.defaultMarker(
                        if (selectablePinIsPickup) BitmapDescriptorFactory.HUE_AZURE
                        else BitmapDescriptorFactory.HUE_ORANGE
                    )
                )
            } else {
                pickupCoord?.let { coord ->
                    val state = remember(coord) {
                        MarkerState(position = LatLng(coord.latitude, coord.longitude))
                    }
                    Marker(
                        state = state,
                        title = pickupLabel,
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
                    )
                }
                destinationCoord?.let { coord ->
                    val state = remember(coord) {
                        MarkerState(position = LatLng(coord.latitude, coord.longitude))
                    }
                    Marker(
                        state = state,
                        title = destinationLabel,
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE)
                    )
                }
            }

            driverCoord?.let { coord ->
                val state = remember(coord) {
                    MarkerState(position = LatLng(coord.latitude, coord.longitude))
                }
                Marker(
                    state = state,
                    title = driverLabel,
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)
                )
            }

            if (polylinePoints.size >= 2) {
                Polyline(
                    points = polylinePoints.map { LatLng(it.latitude, it.longitude) },
                    color = MaterialTheme.colorScheme.primary,
                    width = 10f
                )
            }
        }
    }
}

@Composable
fun MapLocationPickerDialog(
    title: String,
    initialSelection: LocationPointSelection,
    language: AppLanguage,
    isPickup: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (LocationPointSelection) -> Unit
) {
    val fallbackCoord = remember(initialSelection.wilaya) {
        AlgerianWilayas.coordinatesFor(initialSelection.wilaya)
            ?: GeoPointCoord(CoordinateValidator.ALGERIA_CENTER_LAT, CoordinateValidator.ALGERIA_CENTER_LNG)
    }

    var currentCoord by remember {
        mutableStateOf(initialSelection.asCoordOrNull() ?: fallbackCoord)
    }
    var selectedWilaya by remember {
        mutableStateOf(
            AlgerianWilayas.findByName(initialSelection.wilaya)?.englishName
                ?: CoordinateValidator.findNearestWilaya(currentCoord.latitude, currentCoord.longitude).englishName
        )
    }
    var city by remember { mutableStateOf(initialSelection.city) }
    var address by remember { mutableStateOf(initialSelection.address) }
    var showWilayaSearch by remember { mutableStateOf(false) }

    val matchedWilaya = remember(selectedWilaya) {
        AlgerianWilayas.findByName(selectedWilaya)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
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
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                Text(
                    text = stringResource(R.string.loc_map_tap_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LoadxInteractiveRouteMap(
                    pickupCoord = if (isPickup) currentCoord else null,
                    destinationCoord = if (!isPickup) currentCoord else null,
                    selectablePinCoord = currentCoord,
                    selectablePinIsPickup = isPickup,
                    onMapTap = { tapped ->
                        currentCoord = tapped
                        val nearest = CoordinateValidator.findNearestWilaya(tapped.latitude, tapped.longitude)
                        selectedWilaya = nearest.englishName
                        if (city.isBlank()) {
                            city = nearest.cities(language).firstOrNull().orEmpty()
                        }
                    },
                    mapHeight = 230.dp
                )

                OutlinedButton(
                    onClick = { showWilayaSearch = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("map_picker_wilaya_search_btn")
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(matchedWilaya?.displayName(language) ?: selectedWilaya)
                }

                Text(
                    text = stringResource(
                        R.string.loc_selected_coords_format,
                        currentCoord.latitude,
                        currentCoord.longitude
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                if (!CoordinateValidator.isWithinAlgeriaBounds(currentCoord.latitude, currentCoord.longitude)) {
                    Text(
                        text = stringResource(R.string.driver_gps_outside_algeria),
                        style = MaterialTheme.typography.labelSmall,
                        color = LoadxAccentOrange
                    )
                }

                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = {
                        Text(
                            stringResource(
                                if (isPickup) R.string.merchant_cargo_origin_city
                                else R.string.merchant_cargo_dest_city
                            )
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = {
                        Text(
                            stringResource(
                                if (isPickup) R.string.merchant_cargo_pickup_address
                                else R.string.merchant_cargo_delivery_address
                            )
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.admin_action_cancel))
                    }
                    Button(
                        onClick = {
                            onConfirm(
                                LocationPointSelection(
                                    wilaya = selectedWilaya,
                                    city = city.trim(),
                                    address = address.trim(),
                                    latitude = currentCoord.latitude,
                                    longitude = currentCoord.longitude,
                                    selectionMethod = if (MapsConfigHelper.isMapsApiKeyConfigured()) {
                                        LocationSelectionMethod.MAP_TAP
                                    } else {
                                        LocationSelectionMethod.WILAYA_PICKER
                                    }
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("map_picker_confirm_btn")
                    ) {
                        Text(stringResource(R.string.loc_confirm_point))
                    }
                }
            }
        }
    }

    if (showWilayaSearch) {
        SearchableWilayaPickerDialog(
            title = stringResource(R.string.loc_select_wilaya_title),
            selectedWilayaName = selectedWilaya,
            language = language,
            onDismiss = { showWilayaSearch = false },
            onSelect = { wilaya ->
                selectedWilaya = wilaya.englishName
                currentCoord = GeoPointCoord(wilaya.latitude, wilaya.longitude)
                if (city.isBlank()) {
                    city = wilaya.cities(language).firstOrNull().orEmpty()
                }
                showWilayaSearch = false
            }
        )
    }
}

@Composable
fun RouteSummaryCard(
    routeResult: RouteCalculationResult,
    pickupCoord: GeoPointCoord?,
    destinationCoord: GeoPointCoord?,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("route_summary_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Route,
                        contentDescription = stringResource(R.string.route_summary_title),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.route_summary_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (onRetry != null) {
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("route_recalculate_btn")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(stringResource(R.string.route_recalculate))
                    }
                }
            }

            when (routeResult) {
                RouteCalculationResult.Idle -> {
                    Text(
                        text = stringResource(R.string.route_unavailable_coords),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                RouteCalculationResult.Loading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = stringResource(R.string.route_calculating),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                is RouteCalculationResult.Success -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.DirectionsCar,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.route_distance_km_format, routeResult.distanceKm),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = LoadxAccentOrange.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = LoadxAccentOrange,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = formatRouteDuration(routeResult.durationMinutes),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = LoadxAccentOrange
                                )
                            }
                        }
                    }
                }

                is RouteCalculationResult.Unavailable -> {
                    val reasonText = when (routeResult.reason) {
                        RouteUnavailableReason.API_KEY_NOT_CONFIGURED ->
                            stringResource(R.string.route_unavailable_key)
                        RouteUnavailableReason.NETWORK_UNAVAILABLE ->
                            stringResource(R.string.route_unavailable_offline)
                        RouteUnavailableReason.INVALID_COORDINATES ->
                            stringResource(R.string.route_unavailable_coords)
                        RouteUnavailableReason.NO_ROUTE_FOUND ->
                            stringResource(R.string.route_unavailable_no_route)
                        RouteUnavailableReason.API_ERROR ->
                            stringResource(R.string.route_unavailable_api, routeResult.detail)
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = stringResource(R.string.route_unavailable_title),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.route_unavailable_title),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = reasonText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }

            if (pickupCoord != null || destinationCoord != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    pickupCoord?.let {
                        Text(
                            text = "${stringResource(R.string.loc_pickup_pin)}: %.3f, %.3f".format(Locale.US, it.latitude, it.longitude),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    destinationCoord?.let {
                        Text(
                            text = "${stringResource(R.string.loc_dest_pin)}: %.3f, %.3f".format(Locale.US, it.latitude, it.longitude),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OperationRouteDetailsSection(
    operation: Operation,
    driverCoord: GeoPointCoord? = null,
    driverLocationLabel: String = "",
    allowMapToggle: Boolean = true,
    initiallyExpanded: Boolean = false,
    modifier: Modifier = Modifier
) {
    val pickupCoord = remember(operation) { operation.resolvedPickupCoord() }
    val destCoord = remember(operation) { operation.resolvedDestinationCoord() }
    val decodedPolyline = remember(operation.encodedPolyline) {
        PolylineDecoder.decode(operation.encodedPolyline)
    }
    var showMap by remember(initiallyExpanded) { mutableStateOf(initiallyExpanded) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (operation.hasRouteMetrics()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Route, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text(
                            text = stringResource(R.string.route_distance_km_format, operation.estimatedDistanceKm ?: 0.0),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                operation.estimatedDurationMinutes?.let { mins ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = LoadxAccentOrange.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = LoadxAccentOrange, modifier = Modifier.size(16.dp))
                            Text(
                                text = formatRouteDuration(mins),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = LoadxAccentOrange
                            )
                        }
                    }
                }
            }
        } else {
            Text(
                text = stringResource(R.string.route_unavailable_title),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (driverCoord != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = stringResource(R.string.loc_driver_pin),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(
                        R.string.loc_driver_shared_pos_format,
                        driverLocationLabel.ifBlank {
                            CoordinateValidator.formatCoordinates(driverCoord.latitude, driverCoord.longitude) ?: ""
                        }
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(R.string.loc_driver_gps_not_shared),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (allowMapToggle && (pickupCoord != null || destCoord != null)) {
            OutlinedButton(
                onClick = { showMap = !showMap },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("operation_toggle_map_${operation.id}")
            ) {
                Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text(stringResource(if (showMap) R.string.map_hide_map else R.string.map_show_map))
            }
        }

        if (showMap || !allowMapToggle) {
            LoadxInteractiveRouteMap(
                pickupCoord = pickupCoord,
                destinationCoord = destCoord,
                polylinePoints = decodedPolyline,
                driverCoord = driverCoord,
                pickupLabel = operation.originWilaya.ifBlank { stringResource(R.string.loc_pickup_pin) },
                destinationLabel = operation.destinationWilaya.ifBlank { stringResource(R.string.loc_dest_pin) },
                driverLabel = operation.driverName.ifBlank { stringResource(R.string.loc_driver_pin) },
                mapHeight = 200.dp
            )
        }
    }
}
