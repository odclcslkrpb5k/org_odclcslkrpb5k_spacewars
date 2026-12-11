package org.odclcslkrpb5k.spacewars.adapters

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log

/**
 * The tablet's tilt (ER-3: the only code that touches the sensor): gravity in the device's own
 * axes, [gx] towards its right edge and [gy] towards its top, in metres a second squared, from the
 * gravity sensor (or, without one, the accelerometer). Started while the game is on screen, stopped
 * when it leaves. Without either sensor it reads level, and says so once.
 */
class TiltSensor(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? =
        manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    @Volatile
    var gx: Float = 0f
        private set

    @Volatile
    var gy: Float = 0f
        private set

    fun start() {
        val s = sensor
        if (s == null) {
            Log.w(TAG, "no tilt sensor: steering stays level")
            return
        }
        manager?.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        manager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        gx = event.values[0]
        gy = event.values[1]
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

    private companion object {
        const val TAG = "TiltSensor"
    }
}
