package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.DriverSearchMatch
import com.example.core.model.MatchIncompatibilityReason
import com.example.core.model.MatchScoreBreakdown
import com.example.core.model.SmartMatchRouteType
import com.example.ui.screens.driver.DriverStatusBadge
import com.example.ui.screens.driver.formatDzd
import com.example.ui.screens.driver.localizedLabel
import com.example.ui.theme.LoadxAccentOrange
import com.example.ui.theme.LoadxVerifiedBlue
import java.util.Locale

@Composable
fun SmartMatchRouteType.localizedLabel(): String = when (this) {
    SmartMatchRouteType.EXACT_RETURN -> stringResource(R.string.smart_match_route_exact_return)
    SmartMatchRouteType.PARTIAL_ROUTE -> stringResource(R.string.smart_match_route_partial)
    SmartMatchRouteType.EXACT_DIRECT -> stringResource(R.string.smart_match_route_exact_direct)
    SmartMatchRouteType.GENERAL_COMPATIBLE -> stringResource(R.string.smart_match_route_compatible)
}

@Composable
fun SmartMatchRouteType.badgeColors(): Pair<Color, Color> = when (this) {
    SmartMatchRouteType.EXACT_RETURN -> Color(0xFF10B981).copy(alpha = 0.16f) to Color(0xFF047857)
    SmartMatchRouteType.PARTIAL_ROUTE -> LoadxVerifiedBlue.copy(alpha = 0.15f) to LoadxVerifiedBlue
    SmartMatchRouteType.EXACT_DIRECT -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
    SmartMatchRouteType.GENERAL_COMPATIBLE -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun MatchIncompatibilityReason.localizedMessage(): String = when (this) {
    MatchIncompatibilityReason.VEHICLE_NOT_APPROVED -> stringResource(R.string.smart_match_incompat_not_approved)
    MatchIncompatibilityReason.VEHICLE_UNAVAILABLE -> stringResource(R.string.smart_match_incompat_unavailable)
    MatchIncompatibilityReason.DRIVER_UNAVAILABLE -> stringResource(R.string.smart_match_incompat_driver_unavail)
    MatchIncompatibilityReason.NO_COMPATIBLE_VEHICLE -> stringResource(R.string.smart_match_incompat_no_vehicle)
    MatchIncompatibilityReason.INSUFFICIENT_CAPACITY -> stringResource(R.string.smart_match_incompat_capacity)
    MatchIncompatibilityReason.INCOMPATIBLE_VEHICLE_CATEGORY -> stringResource(R.string.smart_match_incompat_category)
    MatchIncompatibilityReason.DIMENSIONS_EXCEED_VEHICLE -> stringResource(R.string.smart_match_incompat_dimensions)
    MatchIncompatibilityReason.DATE_MISMATCH -> stringResource(R.string.smart_match_incompat_date)
    MatchIncompatibilityReason.REQUEST_NOT_OPEN -> stringResource(R.string.smart_match_incompat_closed)
    MatchIncompatibilityReason.DUPLICATE_OFFER_EXISTS -> stringResource(R.string.smart_match_incompat_duplicate)
}

@Composable
fun SmartMatchScoreBadge(
    score: Int,
    isCompatible: Boolean = true,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when {
        !isCompatible -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
        score >= 80 -> Color(0xFF10B981).copy(alpha = 0.16f) to Color(0xFF047857)
        score >= 55 -> LoadxVerifiedBlue.copy(alpha = 0.16f) to LoadxVerifiedBlue
        else -> LoadxAccentOrange.copy(alpha = 0.16f) to LoadxAccentOrange
    }
    DriverStatusBadge(
        label = stringResource(R.string.smart_match_score_format, score.coerceIn(0, 100)),
        containerColor = bg,
        contentColor = fg,
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MatchCriteriaBreakdownRow(
    breakdown: MatchScoreBreakdown,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FactorChip(stringResource(R.string.smart_match_factor_route, breakdown.routePoints, breakdown.maxRoutePoints))
        FactorChip(stringResource(R.string.smart_match_factor_vehicle, breakdown.vehicleCategoryPoints, breakdown.maxVehicleCategoryPoints))
        FactorChip(stringResource(R.string.smart_match_factor_capacity, breakdown.capacityPoints, breakdown.maxCapacityPoints))
        FactorChip(stringResource(R.string.smart_match_factor_schedule, breakdown.datePoints, breakdown.maxDatePoints))
        FactorChip(stringResource(R.string.smart_match_factor_cargo, breakdown.cargoCategoryPoints, breakdown.maxCargoCategoryPoints))
    }
}

@Composable
private fun FactorChip(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun LiveCompatibleDriversPreviewCard(
    matches: List<DriverSearchMatch>,
    hasMinimumRouteAndWeight: Boolean,
    onCompareClick: () -> Unit,
    onSelectDriverForBooking: ((DriverSearchMatch) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("smart_match_live_preview_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.smart_match_live_preview_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (matches.isNotEmpty()) {
                    TextButton(
                        onClick = onCompareClick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("smart_match_compare_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.smart_match_compare_drivers_btn))
                    }
                }
            }

            if (!hasMinimumRouteAndWeight) {
                Text(
                    text = stringResource(R.string.smart_match_live_preview_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (matches.isEmpty()) {
                Text(
                    text = stringResource(R.string.smart_match_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = stringResource(R.string.smart_match_live_preview_count_format, matches.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                matches.take(3).forEach { match ->
                    val (rBg, rFg) = match.routeType.badgeColors()
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = match.driverName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (match.verified) {
                                        Icon(
                                            imageVector = Icons.Rounded.Verified,
                                            contentDescription = null,
                                            tint = LoadxVerifiedBlue,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                SmartMatchScoreBadge(score = match.matchScore)
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DriverStatusBadge(
                                    label = match.routeType.localizedLabel(),
                                    containerColor = rBg,
                                    contentColor = rFg
                                )
                                match.bestVehicle?.let { veh ->
                                    Text(
                                        text = "${veh.resolvedCategory().localizedLabel()} • ${
                                            stringResource(
                                                R.string.smart_match_capacity_rem_format,
                                                formatDzd(veh.resolvedAvailableCapacityKg()),
                                                formatDzd(veh.resolvedMaxCapacityKg())
                                            )
                                        }",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (onSelectDriverForBooking != null) {
                                OutlinedButton(
                                    onClick = { onSelectDriverForBooking(match) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                ) {
                                    Text(stringResource(R.string.smart_match_select_to_book))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CompareCompatibleDriversDialog(
    matches: List<DriverSearchMatch>,
    onDismiss: () -> Unit,
    onBookDriver: ((DriverSearchMatch) -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.smart_match_compare_title)) },
        text = {
            if (matches.isEmpty()) {
                Text(stringResource(R.string.smart_match_empty))
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    matches.take(5).forEach { match ->
                        val bestVeh = match.bestVehicle
                        val (rBg, rFg) = match.routeType.badgeColors()
                        Surface(
                            modifier = Modifier
                                .width(230.dp)
                                .testTag("compare_driver_card_${match.driverUid}"),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = match.driverName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (match.verified) {
                                        Icon(
                                            imageVector = Icons.Rounded.Verified,
                                            contentDescription = null,
                                            tint = LoadxVerifiedBlue,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                SmartMatchScoreBadge(score = match.matchScore)
                                DriverStatusBadge(
                                    label = match.routeType.localizedLabel(),
                                    containerColor = rBg,
                                    contentColor = rFg
                                )
                                HorizontalDivider()
                                Text(
                                    text = match.availabilityStatus.localizedLabel(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (bestVeh != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = bestVeh.brandModel,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = bestVeh.resolvedCategory().localizedLabel(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.smart_match_capacity_rem_format,
                                            formatDzd(bestVeh.resolvedAvailableCapacityKg()),
                                            formatDzd(bestVeh.resolvedMaxCapacityKg())
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.Star, contentDescription = null, tint = LoadxAccentOrange, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "${String.format(Locale.US, "%.1f", match.rating)} (${match.completedOperationsCount})",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                match.matchedTrip?.let { trip ->
                                    Text(
                                        text = "${trip.originWilaya} -> ${trip.destinationWilaya}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                HorizontalDivider()
                                MatchCriteriaBreakdownRow(breakdown = match.scoreBreakdown)
                                if (onBookDriver != null) {
                                    Button(
                                        onClick = { onBookDriver(match) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(stringResource(R.string.smart_match_select_to_book))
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
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}
