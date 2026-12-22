package dev.videodiary.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SphereTest {
    @Test
    fun pointsAreOnTheBallAndEarlierOnesAreNearerToTheFront() {
        for (count in listOf(1, 3, 40)) {
            val points = spherePoints(count)
            assertEquals(count, points.size)
            points.forEach { assertEquals(1f, it.x * it.x + it.y * it.y + it.z * it.z, 0.001f) }
            assertEquals(points.map { it.z }.sortedDescending(), points.map { it.z })
            assertTrue(points.first().z > 0.5f)
        }
    }
}
