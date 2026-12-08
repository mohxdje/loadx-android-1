package com.example.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.core.model.AlgerianWilaya
import com.example.core.model.CoordinateValidator
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

sealed interface DeviceLocationResult {
    data class Success(
        val latitude: Double,
        val longitude: Double,
        val nearestWilaya: AlgerianWilaya
    ) : DeviceLocationResult

    data object PermissionMissing : DeviceLocationResult
    data object GpsDisabled : DeviceLocationResult
    data class Failed(val message: String) : DeviceLocationResult
}

class DeviceLocationProvider(context: Context) {
    private val appContext = context.applicationContext
    private val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)
    private val locationManager =
        appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    fun hasAnyLocationPermission(): Boolean =
        hasFineLocationPermission() ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

    fun isDeviceLocationEnabled(): Boolean {
        val manager = locationManager ?: return false
        return LocationManagerCompat.isLocationEnabled(manager)
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(): DeviceLocationResult {
        if (!hasAnyLocationPermission()) {
            return DeviceLocationResult.PermissionMissing
        }
        if (!isDeviceLocationEnabled()) {
            return DeviceLocationResult.GpsDisabled
        }

        val priority = if (hasFineLocationPermission()) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        val request = CurrentLocationRequest.Builder()
            .setPriority(priority)
            .setMaxUpdateAgeMillis(30_000L)
            .setDurationMillis(15_000L)
            .build()

        val cancellationSource = CancellationTokenSource()
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { cancellationSource.cancel() }
            fusedClient.getCurrentLocation(request, cancellationSource.token)
                .addOnSuccessListener { location ->
                    if (!continuation.isActive) return@addOnSuccessListener
                    if (location == null ||
                        !CoordinateValidator.isValidCoordinate(location.latitude, location.longitude)
                    ) {
                        continuation.resume(
                            DeviceLocationResult.Failed("Current location unavailable. Check GPS signal.")
                        )
                    } else {
                        val nearest = CoordinateValidator.findNearestWilaya(
                            latitude = location.latitude,
                            longitude = location.longitude
                        )
                        continuation.resume(
                            DeviceLocationResult.Success(
                                latitude = location.latitude,
                                longitude = location.longitude,
                                nearestWilaya = nearest
                            )
                        )
                    }
                }
                .addOnFailureListener { error ->
                    if (!continuation.isActive) return@addOnFailureListener
                    continuation.resume(
                        DeviceLocationResult.Failed(
                            error.localizedMessage ?: "Unable to obtain device location."
                        )
                    )
                }
        }
    }
}
