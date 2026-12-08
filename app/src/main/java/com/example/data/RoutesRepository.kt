package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.core.model.CoordinateValidator
import com.example.core.model.MapsConfigHelper
import com.example.core.model.PolylineDecoder
import com.example.core.model.RouteCalculationResult
import com.example.core.model.RouteUnavailableReason
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import java.io.IOException
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = false)
data class ComputeRoutesRequest(
    val origin: RouteWaypoint,
    val destination: RouteWaypoint,
    val travelMode: String = "DRIVE",
    val routingPreference: String = "TRAFFIC_AWARE",
    val computeAlternativeRoutes: Boolean = false,
    val units: String = "METRIC",
    val languageCode: String = "en-US"
)

@JsonClass(generateAdapter = false)
data class RouteWaypoint(
    val location: RouteLocation
)

@JsonClass(generateAdapter = false)
data class RouteLocation(
    val latLng: RouteLatLng
)

@JsonClass(generateAdapter = false)
data class RouteLatLng(
    val latitude: Double,
    val longitude: Double
)

@JsonClass(generateAdapter = false)
data class ComputeRoutesResponse(
    val routes: List<ComputedRoute>? = null
)

@JsonClass(generateAdapter = false)
data class ComputedRoute(
    val distanceMeters: Long? = null,
    val duration: String? = null,
    val polyline: ComputedPolyline? = null
)

@JsonClass(generateAdapter = false)
data class ComputedPolyline(
    val encodedPolyline: String? = null
)

interface GoogleRoutesApiService {
    @POST("directions/v2:computeRoutes")
    suspend fun computeRoutes(
        @Header("X-Goog-Api-Key") apiKey: String,
        @Header("X-Goog-FieldMask") fieldMask: String = DEFAULT_FIELD_MASK,
        @Body request: ComputeRoutesRequest
    ): Response<ComputeRoutesResponse>

    companion object {
        const val BASE_URL = "https://routes.googleapis.com/"
        const val DEFAULT_FIELD_MASK =
            "routes.distanceMeters,routes.duration,routes.polyline.encodedPolyline"
    }
}

class RoutesRepository(
    private val appContext: Context? = null,
    private val apiKeyProvider: () -> String = { MapsConfigHelper.apiKey() },
    private val apiService: GoogleRoutesApiService = createDefaultService(),
    private val networkChecker: () -> Boolean = { isDeviceOnline(appContext) }
) {

    suspend fun computeDrivingRoute(
        originLat: Double?,
        originLng: Double?,
        destLat: Double?,
        destLng: Double?,
        languageCode: String = "en-US"
    ): RouteCalculationResult = withContext(Dispatchers.IO) {
        if (!CoordinateValidator.isValidCoordinate(originLat, originLng) ||
            !CoordinateValidator.isValidCoordinate(destLat, destLng)
        ) {
            return@withContext RouteCalculationResult.Unavailable(
                reason = RouteUnavailableReason.INVALID_COORDINATES,
                detail = "Pickup or destination coordinates are missing or invalid."
            )
        }

        val apiKey = apiKeyProvider().trim()
        if (!MapsConfigHelper.isMapsApiKeyConfigured(apiKey)) {
            return@withContext RouteCalculationResult.Unavailable(
                reason = RouteUnavailableReason.API_KEY_NOT_CONFIGURED,
                detail = "Configure MAPS_API_KEY in AI Studio Secrets to calculate road routes."
            )
        }

        if (!networkChecker()) {
            return@withContext RouteCalculationResult.Unavailable(
                reason = RouteUnavailableReason.NETWORK_UNAVAILABLE,
                detail = "No active internet connection."
            )
        }

        val request = ComputeRoutesRequest(
            origin = RouteWaypoint(
                location = RouteLocation(
                    latLng = RouteLatLng(originLat!!, originLng!!)
                )
            ),
            destination = RouteWaypoint(
                location = RouteLocation(
                    latLng = RouteLatLng(destLat!!, destLng!!)
                )
            ),
            travelMode = "DRIVE",
            routingPreference = "TRAFFIC_AWARE",
            computeAlternativeRoutes = false,
            units = "METRIC",
            languageCode = languageCode
        )

        try {
            val response = apiService.computeRoutes(apiKey = apiKey, request = request)
            if (!response.isSuccessful) {
                return@withContext RouteCalculationResult.Unavailable(
                    reason = RouteUnavailableReason.API_ERROR,
                    detail = "Routes API HTTP ${response.code()}"
                )
            }
            val firstRoute = response.body()?.routes?.firstOrNull()
                ?: return@withContext RouteCalculationResult.Unavailable(
                    reason = RouteUnavailableReason.NO_ROUTE_FOUND,
                    detail = "No drivable road route was returned between these coordinates."
                )

            val meters = firstRoute.distanceMeters ?: 0L
            val durationMinutes = PolylineDecoder.parseDurationMinutes(firstRoute.duration)
            if (meters <= 0L || durationMinutes == null) {
                return@withContext RouteCalculationResult.Unavailable(
                    reason = RouteUnavailableReason.NO_ROUTE_FOUND,
                    detail = "Route response omitted distance or duration."
                )
            }

            val encoded = firstRoute.polyline?.encodedPolyline.orEmpty()
            val decoded = PolylineDecoder.decode(encoded)
            RouteCalculationResult.Success(
                distanceKm = PolylineDecoder.metersToKilometers(meters),
                durationMinutes = durationMinutes,
                encodedPolyline = encoded,
                polylinePoints = decoded
            )
        } catch (_: IOException) {
            RouteCalculationResult.Unavailable(
                reason = RouteUnavailableReason.NETWORK_UNAVAILABLE,
                detail = "Network request failed while contacting Google Routes API."
            )
        } catch (t: Throwable) {
            RouteCalculationResult.Unavailable(
                reason = RouteUnavailableReason.API_ERROR,
                detail = t.localizedMessage ?: "Routes calculation error"
            )
        }
    }

    companion object {
        private fun createDefaultService(): GoogleRoutesApiService {
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
            val moshi = Moshi.Builder()
                .add(KotlinJsonAdapterFactory())
                .build()
            return Retrofit.Builder()
                .baseUrl(GoogleRoutesApiService.BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(GoogleRoutesApiService::class.java)
        }

        private fun isDeviceOnline(context: Context?): Boolean {
            if (context == null) return true
            val manager =
                context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    ?: return true
            val network = manager.activeNetwork ?: return false
            val capabilities = manager.getNetworkCapabilities(network) ?: return false
            return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }
}
