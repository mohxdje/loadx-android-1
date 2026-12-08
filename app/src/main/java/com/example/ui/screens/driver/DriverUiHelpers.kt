package com.example.ui.screens.driver

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.AlgerianWilayas
import com.example.core.model.AppLanguage
import com.example.core.model.DriverAvailabilityStatus
import com.example.core.model.OfferIncompatibilityReason
import com.example.core.model.OfferStatus
import com.example.core.model.OperationStatus
import com.example.core.model.VehicleAvailabilityStatus
import com.example.core.model.VehicleCategory
import com.example.core.model.VehicleStatus
import com.example.ui.theme.LoadxAccentOrange
import com.example.ui.theme.LoadxVerifiedBlue
import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal const val MILLIS_PER_DAY = 86_400_000L

@Composable
fun VehicleCategory.localizedLabel(): String = when (this) {
    VehicleCategory.VAN -> stringResource(R.string.veh_cat_van)
    VehicleCategory.RENAULT_MASTER -> stringResource(R.string.veh_cat_renault_master)
    VehicleCategory.PICKUP_TRUCK -> stringResource(R.string.veh_cat_pickup)
    VehicleCategory.MEDIUM_TRUCK -> stringResource(R.string.veh_cat_medium)
    VehicleCategory.LARGE_TRUCK -> stringResource(R.string.veh_cat_large)
    VehicleCategory.REFRIGERATED_TRUCK -> stringResource(R.string.veh_cat_refrigerated)
    VehicleCategory.OTHER_COMMERCIAL -> stringResource(R.string.veh_cat_other)
}

@Composable
fun VehicleAvailabilityStatus.localizedLabel(): String = when (this) {
    VehicleAvailabilityStatus.AVAILABLE -> stringResource(R.string.veh_avail_available)
    VehicleAvailabilityStatus.IN_TRIP -> stringResource(R.string.veh_avail_in_trip)
    VehicleAvailabilityStatus.MAINTENANCE -> stringResource(R.string.veh_avail_maintenance)
    VehicleAvailabilityStatus.UNAVAILABLE -> stringResource(R.string.veh_avail_unavailable)
}

@Composable
fun DriverAvailabilityStatus.localizedLabel(): String = when (this) {
    DriverAvailabilityStatus.AVAILABLE -> stringResource(R.string.driver_avail_available)
    DriverAvailabilityStatus.ON_TRIP -> stringResource(R.string.driver_avail_on_trip)
    DriverAvailabilityStatus.UNAVAILABLE -> stringResource(R.string.driver_avail_unavailable)
}

@Composable
fun OfferIncompatibilityReason.localizedMessage(): String = when (this) {
    OfferIncompatibilityReason.NO_ELIGIBLE_VEHICLE -> stringResource(R.string.driver_offer_incompat_no_vehicle)
    OfferIncompatibilityReason.INCOMPATIBLE_CATEGORY -> stringResource(R.string.driver_offer_incompat_category)
    OfferIncompatibilityReason.INSUFFICIENT_CAPACITY -> stringResource(R.string.driver_offer_incompat_capacity)
    OfferIncompatibilityReason.DUPLICATE_OFFER_EXISTS -> stringResource(R.string.driver_offer_incompat_duplicate)
    OfferIncompatibilityReason.CARGO_NO_LONGER_OPEN -> stringResource(R.string.driver_offer_blocked_msg)
}

@Composable
fun VehicleStatus.badgeColors(): Pair<Color, Color> = when (this) {
    VehicleStatus.APPROVED -> Color(0xFF10B981).copy(alpha = 0.16f) to Color(0xFF047857)
    VehicleStatus.PENDING -> LoadxAccentOrange.copy(alpha = 0.16f) to LoadxAccentOrange
    VehicleStatus.REJECTED,
    VehicleStatus.SUSPENDED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
}

@Composable
fun OperationStatus.badgeColors(): Pair<Color, Color> = when (this) {
    OperationStatus.PUBLISHED,
    OperationStatus.REQUESTED -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
    OperationStatus.ACCEPTED,
    OperationStatus.ACTIVE -> LoadxAccentOrange.copy(alpha = 0.18f) to LoadxAccentOrange
    OperationStatus.COMPLETED -> Color(0xFF10B981).copy(alpha = 0.16f) to Color(0xFF047857)
    OperationStatus.CANCELLED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
}

@Composable
fun OfferStatus.badgeColors(): Pair<Color, Color> = when (this) {
    OfferStatus.PENDING -> LoadxAccentOrange.copy(alpha = 0.16f) to LoadxAccentOrange
    OfferStatus.ACCEPTED -> Color(0xFF10B981).copy(alpha = 0.16f) to Color(0xFF047857)
    OfferStatus.REJECTED,
    OfferStatus.WITHDRAWN -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
}

fun formatDzd(amount: Double): String {
    val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
        maximumFractionDigits = 0
    }
    return formatter.format(amount.toLong())
}

fun formatDateShort(millis: Long?): String {
    if (millis == null || millis <= 0L) return "—"
    return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(millis))
}

fun formatTimestampShort(ts: Timestamp?): String {
    if (ts == null) return "—"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(ts.toDate())
}

@Composable
fun DriverStatusBadge(
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun DriverVerifiedChip(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = LoadxVerifiedBlue.copy(alpha = 0.15f),
        border = BorderStroke(1.dp, LoadxVerifiedBlue.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Verified,
                contentDescription = stringResource(R.string.cd_verified_badge),
                tint = LoadxVerifiedBlue,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = stringResource(R.string.badge_verified),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = LoadxVerifiedBlue
            )
        }
    }
}

@Composable
fun DriverLoadingCard() {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
fun DriverEmptyCard(message: String) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Inbox,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun DriverErrorCard(message: String) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
fun WilayaDropdownField(
    label: String,
    selectedWilaya: String,
    language: AppLanguage,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(false) }
    val display = remember(selectedWilaya, language) {
        val normalized = AlgerianWilayas.normalize(selectedWilaya)
        AlgerianWilayas.all.firstOrNull { it.englishName.equals(normalized, ignoreCase = true) }
            ?.displayName(language) ?: selectedWilaya.ifBlank { "—" }
    }

    OutlinedButton(
        onClick = { showPicker = true },
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = display,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Icon(imageVector = Icons.Rounded.ArrowDropDown, contentDescription = null)
    }

    if (showPicker) {
        com.example.ui.components.SearchableWilayaPickerDialog(
            title = label,
            selectedWilayaName = selectedWilaya,
            language = language,
            onDismiss = { showPicker = false },
            onSelect = { wilaya ->
                onSelect(wilaya.englishName)
                showPicker = false
            }
        )
    }
}

@Composable
fun DateStepperField(
    label: String,
    dateMillis: Long,
    onChange: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatDateShort(dateMillis),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Row {
                TextButton(
                    onClick = { onChange((dateMillis - MILLIS_PER_DAY).coerceAtLeast(System.currentTimeMillis() - MILLIS_PER_DAY)) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.driver_date_minus_day))
                }
                TextButton(
                    onClick = { onChange(dateMillis + MILLIS_PER_DAY) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.driver_date_plus_day))
                }
            }
        }
    }
}
