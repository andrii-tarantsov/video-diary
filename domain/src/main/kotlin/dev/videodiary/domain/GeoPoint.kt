package dev.videodiary.domain

import kotlin.math.roundToLong

/** Where a note was recorded. */
data class GeoPoint(val lat: Double, val lon: Double, val exact: Boolean, val placeName: String? = null)

/** An approximate point keeps two decimal places of the coordinates, about 1.1 km. */
fun geoPoint(lat: Double, lon: Double, exact: Boolean, placeName: String? = null): GeoPoint {
    fun keep(value: Double) = if (exact) value else (value * 100).roundToLong() / 100.0
    return GeoPoint(keep(lat), keep(lon), exact, placeName)
}
