package com.example.ui.screens.merchant

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.core.model.CargoCategory
import com.example.core.model.CargoValidationError
import com.example.core.model.CompanyVerificationStatus
import com.example.ui.theme.LoadxAccentOrange
import com.example.ui.theme.LoadxVerifiedBlue

@Composable
fun CargoCategory.localizedLabel(): String = when (this) {
    CargoCategory.FOOD_BEVERAGE -> stringResource(R.string.cargo_cat_food)
    CargoCategory.CONSTRUCTION -> stringResource(R.string.cargo_cat_construction)
    CargoCategory.RETAIL_TEXTILE -> stringResource(R.string.cargo_cat_retail)
    CargoCategory.ELECTRONICS -> stringResource(R.string.cargo_cat_electronics)
    CargoCategory.AGRICULTURE -> stringResource(R.string.cargo_cat_agriculture)
    CargoCategory.PHARMACEUTICAL -> stringResource(R.string.cargo_cat_pharma)
    CargoCategory.INDUSTRIAL -> stringResource(R.string.cargo_cat_industrial)
    CargoCategory.FURNITURE -> stringResource(R.string.cargo_cat_furniture)
    CargoCategory.OTHER -> stringResource(R.string.cargo_cat_other)
}

@Composable
fun CompanyVerificationStatus.localizedLabel(): String = when (this) {
    CompanyVerificationStatus.UNSUBMITTED -> stringResource(R.string.merchant_verify_unsubmitted)
    CompanyVerificationStatus.PENDING -> stringResource(R.string.merchant_verify_pending)
    CompanyVerificationStatus.VERIFIED -> stringResource(R.string.merchant_verify_verified)
    CompanyVerificationStatus.REJECTED -> stringResource(R.string.merchant_verify_rejected)
}

@Composable
fun CompanyVerificationStatus.badgeColors(): Pair<Color, Color> = when (this) {
    CompanyVerificationStatus.VERIFIED -> LoadxVerifiedBlue.copy(alpha = 0.16f) to LoadxVerifiedBlue
    CompanyVerificationStatus.PENDING -> LoadxAccentOrange.copy(alpha = 0.16f) to LoadxAccentOrange
    CompanyVerificationStatus.UNSUBMITTED -> Color(0xFF64748B).copy(alpha = 0.15f) to Color(0xFF475569)
    CompanyVerificationStatus.REJECTED -> Color(0xFFDC2626).copy(alpha = 0.15f) to Color(0xFFDC2626)
}

@Composable
fun CargoValidationError.localizedMessage(): String = when (this) {
    CargoValidationError.TITLE_REQUIRED -> stringResource(R.string.cargo_err_title)
    CargoValidationError.DESCRIPTION_REQUIRED -> stringResource(R.string.cargo_err_desc)
    CargoValidationError.ORIGIN_WILAYA_REQUIRED -> stringResource(R.string.cargo_err_origin_wilaya)
    CargoValidationError.ORIGIN_CITY_REQUIRED -> stringResource(R.string.cargo_err_origin_city)
    CargoValidationError.PICKUP_ADDRESS_REQUIRED -> stringResource(R.string.cargo_err_pickup_addr)
    CargoValidationError.DESTINATION_WILAYA_REQUIRED -> stringResource(R.string.cargo_err_dest_wilaya)
    CargoValidationError.DESTINATION_CITY_REQUIRED -> stringResource(R.string.cargo_err_dest_city)
    CargoValidationError.DELIVERY_ADDRESS_REQUIRED -> stringResource(R.string.cargo_err_delivery_addr)
    CargoValidationError.INVALID_WEIGHT -> stringResource(R.string.cargo_err_weight)
    CargoValidationError.INVALID_DIMENSIONS -> stringResource(R.string.cargo_err_dims)
    CargoValidationError.INVALID_PACKAGE_COUNT -> stringResource(R.string.cargo_err_packages)
    CargoValidationError.PREFERRED_DATE_REQUIRED -> stringResource(R.string.cargo_err_pref_date)
    CargoValidationError.DELIVERY_DEADLINE_REQUIRED -> stringResource(R.string.cargo_err_deadline)
    CargoValidationError.DEADLINE_BEFORE_PREFERRED -> stringResource(R.string.cargo_err_deadline_order)
    CargoValidationError.INVALID_PRICE -> stringResource(R.string.cargo_err_price)
}
