package dev.videodiary.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class GeoPointTest {
    @Test
    fun approximatePointIsRounded() {
        assertEquals(GeoPoint(50.45, -9.14, false), geoPoint(50.45466, -9.13934, exact = false))
        assertEquals(GeoPoint(50.45466, -9.13934, true), geoPoint(50.45466, -9.13934, exact = true))
    }
}
