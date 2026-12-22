package dev.videodiary.capture

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Magnetic compass direction, in degrees, that the back of an upright phone points at. Emits nothing on a phone
 * without the sensor.
 */
fun backHeading(context: Context): Flow<Int> = callbackFlow {
    val manager = context.getSystemService(SensorManager::class.java)
    val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    val listener = object : SensorEventListener {
        private val rotation = FloatArray(9)
        private val upright = FloatArray(9)
        private val orientation = FloatArray(3)

        override fun onSensorChanged(event: SensorEvent) {
            SensorManager.getRotationMatrixFromVector(rotation, event.values)
            // The phone is held vertically, so its camera axis takes the place of the top edge.
            SensorManager.remapCoordinateSystem(rotation, SensorManager.AXIS_X, SensorManager.AXIS_Z, upright)
            SensorManager.getOrientation(upright, orientation)
            trySend((Math.toDegrees(orientation[0].toDouble()).roundToInt() + 360) % 360)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
    awaitClose { manager.unregisterListener(listener) }
}.distinctUntilChanged()

/** Battery charge in percent, or null if the system does not report it. */
fun batteryPercent(context: Context): Int? {
    val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
    val level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    return if (level >= 0 && scale > 0) level * 100 / scale else null
}
