package dev.metro.launcher.ui.motion

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset

/**
 * How the phone is tilted away from the way you usually hold it, from -1 to 1 on each screen
 * axis. Drives the glow that slides across tiles. Null when off (or in screenshots).
 */
val LocalTilt = staticCompositionLocalOf<State<Offset>?> { null }

/**
 * Listens to the gravity sensor. Two filters: a quick one for the current tilt and a very slow
 * one for "how you're holding it", so the glow moves when you tilt and drifts back to the middle
 * when you settle into a new position.
 */
class TiltSensor(private val context: Context) : SensorEventListener {
    val tilt = mutableStateOf(Offset.Zero)
    private val sensors = context.getSystemService(SensorManager::class.java)
    private var fx = 0f
    private var fy = 0f
    private var bx = Float.NaN
    private var by = Float.NaN

    fun start() {
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        sensors?.unregisterListener(this)
        bx = Float.NaN
    }

    override fun onSensorChanged(event: SensorEvent) {
        // Turn the device's axes into the screen's, which depend on how it's rotated.
        val rotation = runCatching { context.display?.rotation }.getOrNull() ?: Surface.ROTATION_0
        val (x, y) = when (rotation) {
            Surface.ROTATION_90 -> -event.values[1] to event.values[0]
            Surface.ROTATION_180 -> -event.values[0] to -event.values[1]
            Surface.ROTATION_270 -> event.values[1] to -event.values[0]
            else -> event.values[0] to event.values[1]
        }
        if (bx.isNaN()) {
            bx = x; by = y; fx = x; fy = y
        }
        fx += (x - fx) * 0.15f
        fy += (y - fy) * 0.15f
        bx += (x - bx) * 0.004f
        by += (y - by) * 0.004f
        // About 25 degrees of tilt takes the glow all the way to a corner.
        tilt.value = Offset(((bx - fx) / 4f).coerceIn(-1f, 1f), ((fy - by) / 4f).coerceIn(-1f, 1f))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

/**
 * A soft white glow towards the side the light falls on: it sits in the middle when the phone is
 * held normally and slides into a corner as it tilts.
 */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTiltGlow(tilt: Offset, strength: Float = 0.16f) {
    val c = Offset(size.width / 2f - tilt.x * size.width * 0.75f, size.height / 2f - tilt.y * size.height * 0.75f)
    val r = maxOf(size.width, size.height) * 0.85f
    drawRect(
        androidx.compose.ui.graphics.Brush.radialGradient(
            listOf(androidx.compose.ui.graphics.Color.White.copy(alpha = strength), androidx.compose.ui.graphics.Color.Transparent),
            center = c,
            radius = r,
        ),
    )
}
