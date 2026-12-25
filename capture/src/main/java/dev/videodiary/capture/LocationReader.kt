package dev.videodiary.capture

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

data class Fix(val lat: Double, val lon: Double, val placeName: String? = null)

/** The position of the phone, from the location service of the system. */
class LocationReader(private val context: Context) {

    /**
     * Emits what is known, each value better than the one before: a recent position that the system already has,
     * the current position, and the current position with the name of the place. Emits nothing without permission.
     */
    @SuppressLint("MissingPermission")
    fun read(exact: Boolean): Flow<Fix> = flow {
        val fine = hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        if (!fine && !hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)) return@flow
        val manager = context.getSystemService(LocationManager::class.java)
        val provider = provider(manager, fine) ?: return@flow

        manager.getLastKnownLocation(provider)
            ?.takeIf { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < RECENT_NANOS }
            ?.let { emit(Fix(it.latitude, it.longitude)) }
        val current = current(manager, provider, exact) ?: return@flow
        emit(Fix(current.latitude, current.longitude))
        placeName(current)?.let { emit(Fix(current.latitude, current.longitude, it)) }
    }

    private fun provider(manager: LocationManager, fine: Boolean): String? = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && manager.hasProvider(LocationManager.FUSED_PROVIDER) ->
            LocationManager.FUSED_PROVIDER
        manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
        fine && manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
        else -> null
    }

    @SuppressLint("MissingPermission")
    private suspend fun current(manager: LocationManager, provider: String, exact: Boolean): Location? =
        suspendCancellableCoroutine { continuation ->
            val cancel = CancellationSignal()
            continuation.invokeOnCancellation { cancel.cancel() }
            val executor = ContextCompat.getMainExecutor(context)
            if (exact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // By default the system answers from Wi-Fi and cell towers; an exact point needs the satellites.
                val request = LocationRequest.Builder(0).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build()
                manager.getCurrentLocation(provider, request, cancel, executor) { continuation.resume(it) }
            } else {
                LocationManagerCompat.getCurrentLocation(manager, provider, cancel, executor) { continuation.resume(it) }
            }
        }

    /** Town and country in the language of the phone. Null without a network or a geocoding service. */
    @Suppress("DEPRECATION")
    private suspend fun placeName(location: Location): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        runCatching {
            val address = Geocoder(context, Locale.getDefault())
                .getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()
            // The town; if the geocoder names none, the district before the province.
            listOfNotNull(address?.locality ?: address?.subAdminArea ?: address?.adminArea, address?.countryName)
                .joinToString(", ").ifEmpty { null }
        }.getOrNull()
    }

    private companion object {
        const val RECENT_NANOS = 2 * 60 * 1_000_000_000L
    }
}
