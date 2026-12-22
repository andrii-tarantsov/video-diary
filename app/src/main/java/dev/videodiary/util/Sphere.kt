package dev.videodiary.util

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A point on a ball of radius 1; [z] points to the viewer, [y] down. */
data class SpherePoint(val x: Float, val y: Float, val z: Float)

/**
 * Evenly spread points on a spiral that starts next to the middle of the front, so earlier items are nearer to
 * the middle. A few items stay on the front half; from 16 items on the whole ball is used.
 */
fun spherePoints(count: Int): List<SpherePoint> {
    val golden = PI * (3 - sqrt(5.0))
    val span = (count / 8.0).coerceIn(0.7, 2.0)
    return List(count) { index ->
        val z = 1 - (index + 0.3) / count * span
        val ring = sqrt((1 - z * z).coerceAtLeast(0.0))
        val angle = index * golden
        SpherePoint((ring * cos(angle)).toFloat(), (ring * sin(angle)).toFloat(), z.toFloat())
    }
}
