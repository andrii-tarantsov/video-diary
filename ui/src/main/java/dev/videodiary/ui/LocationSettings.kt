package dev.videodiary.ui

import android.Manifest
import android.content.Context
import dev.videodiary.capture.LocationReader
import dev.videodiary.capture.hasPermission
import dev.videodiary.domain.GeoPoint
import dev.videodiary.domain.geoPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What the screens need to know about saving the place of a recording. */
class LocationSettings(
    val exact: Boolean,
    val onExactChange: (Boolean) -> Unit,
    val asked: () -> Boolean,
    val onAsked: () -> Unit,
)

/** Android shows the choice between precise and approximate only if both are requested together. */
internal fun locationPermissions(exact: Boolean): Array<String> =
    if (exact) {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    } else {
        arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

/** The positions of the phone as points of a note. */
internal fun locationPoints(context: Context, exact: Boolean): Flow<GeoPoint> =
    LocationReader(context.applicationContext).read(exact).map { geoPoint(it.lat, it.lon, exact, it.placeName) }

internal fun locationGranted(context: Context): Boolean =
    hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
