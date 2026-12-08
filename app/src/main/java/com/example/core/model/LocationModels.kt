package com.example.core.model

import com.example.BuildConfig
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class GeoPointCoord(
    val latitude: Double,
    val longitude: Double
)

enum class LocationSelectionMethod {
    WILAYA_PICKER,
    MAP_TAP,
    CURRENT_GPS
}

data class LocationPointSelection(
    val wilaya: String = "",
    val city: String = "",
    val address: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val selectionMethod: LocationSelectionMethod = LocationSelectionMethod.WILAYA_PICKER
) {
    val hasValidCoordinates: Boolean
        get() = CoordinateValidator.isValidCoordinate(latitude, longitude)

    fun asCoordOrNull(): GeoPointCoord? =
        if (hasValidCoordinates) GeoPointCoord(latitude!!, longitude!!) else null
}

enum class RouteUnavailableReason {
    API_KEY_NOT_CONFIGURED,
    NETWORK_UNAVAILABLE,
    INVALID_COORDINATES,
    NO_ROUTE_FOUND,
    API_ERROR
}

sealed interface RouteCalculationResult {
    data object Idle : RouteCalculationResult
    data object Loading : RouteCalculationResult
    data class Success(
        val distanceKm: Double,
        val durationMinutes: Int,
        val encodedPolyline: String,
        val polylinePoints: List<GeoPointCoord>
    ) : RouteCalculationResult

    data class Unavailable(
        val reason: RouteUnavailableReason,
        val detail: String = ""
    ) : RouteCalculationResult
}

object MapsConfigHelper {
    private val placeholderValues = setOf(
        "",
        "null",
        "MAPS_API_KEY_DEFAULT_VALUE",
        "MY_MAPS_API_KEY",
        "YOUR_MAPS_API_KEY",
        "YOUR_GOOGLE_MAPS_AND_ROUTES_API_KEY"
    )

    fun apiKey(): String = BuildConfig.MAPS_API_KEY.trim()

    fun isMapsApiKeyConfigured(key: String = apiKey()): Boolean {
        val trimmed = key.trim()
        if (trimmed in placeholderValues) return false
        if (trimmed.startsWith("YOUR_", ignoreCase = true)) return false
        return trimmed.length >= 20
    }
}

object CoordinateValidator {
    const val ALGERIA_CENTER_LAT = 28.0339
    const val ALGERIA_CENTER_LNG = 1.6596
    const val ALGERIA_MIN_LAT = 18.8
    const val ALGERIA_MAX_LAT = 37.3
    const val ALGERIA_MIN_LNG = -8.8
    const val ALGERIA_MAX_LNG = 12.1

    fun isValidLatitude(latitude: Double?): Boolean =
        latitude != null && latitude.isFinite() && latitude in -90.0..90.0

    fun isValidLongitude(longitude: Double?): Boolean =
        longitude != null && longitude.isFinite() && longitude in -180.0..180.0

    fun isValidCoordinate(latitude: Double?, longitude: Double?): Boolean {
        if (!isValidLatitude(latitude) || !isValidLongitude(longitude)) return false
        return !(latitude == 0.0 && longitude == 0.0)
    }

    fun isWithinAlgeriaBounds(latitude: Double?, longitude: Double?): Boolean {
        if (!isValidCoordinate(latitude, longitude)) return false
        val lat = latitude!!
        val lng = longitude!!
        return lat in ALGERIA_MIN_LAT..ALGERIA_MAX_LAT && lng in ALGERIA_MIN_LNG..ALGERIA_MAX_LNG
    }

    /**
     * Ranks Algerian wilayas strictly to suggest the nearest administrative wilaya label for a map pin.
     * Never used as a road distance or ETA estimate.
     */
    fun findNearestWilaya(latitude: Double, longitude: Double): AlgerianWilaya {
        val cosLat = cos(Math.toRadians(latitude)).coerceAtLeast(0.2)
        return AlgerianWilayas.all.minBy { wilaya ->
            val dLat = wilaya.latitude - latitude
            val dLng = (wilaya.longitude - longitude) * cosLat
            sqrt(dLat * dLat + dLng * dLng)
        }
    }

    fun formatCoordinates(latitude: Double?, longitude: Double?): String? {
        if (!isValidCoordinate(latitude, longitude)) return null
        return "%.5f, %.5f".format(java.util.Locale.US, latitude, longitude)
    }
}

object PolylineDecoder {
    fun decode(encoded: String): List<GeoPointCoord> {
        if (encoded.isBlank()) return emptyList()
        val path = mutableListOf<GeoPointCoord>()
        var index = 0
        val len = encoded.length
        var lat = 0
        var lng = 0

        try {
            while (index < len) {
                var result = 0
                var shift = 0
                var b: Int
                do {
                    if (index >= len) return path
                    b = encoded[index++].code - 63
                    result = result or ((b and 0x1f) shl shift)
                    shift += 5
                } while (b >= 0x20)
                val dLat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
                lat += dLat

                result = 0
                shift = 0
                do {
                    if (index >= len) return path
                    b = encoded[index++].code - 63
                    result = result or ((b and 0x1f) shl shift)
                    shift += 5
                } while (b >= 0x20)
                val dLng = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
                lng += dLng

                path.add(GeoPointCoord(lat / 1e5, lng / 1e5))
            }
        } catch (_: IndexOutOfBoundsException) {
            return path
        }
        return path
    }

    fun parseDurationMinutes(durationRaw: String?): Int? {
        val trimmed = durationRaw?.trim().orEmpty()
        if (!trimmed.endsWith("s")) return null
        val seconds = trimmed.dropLast(1).toDoubleOrNull() ?: return null
        if (!seconds.isFinite() || seconds < 0.0) return null
        if (seconds == 0.0) return 0
        return ceil(seconds / 60.0).toInt().coerceAtLeast(1)
    }

    fun metersToKilometers(distanceMeters: Long): Double {
        if (distanceMeters <= 0L) return 0.0
        val km = distanceMeters / 1000.0
        return (km * 10.0).roundToInt() / 10.0
    }
}
