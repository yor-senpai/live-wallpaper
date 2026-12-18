package com.m7wall.livewallpaper.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * Low-pass filtered tilt offset in [-1, 1] for subtle parallax reactivity.
 */
class TiltProvider(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gravitySensor =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    @Volatile
    var x: Float = 0f
        private set

    @Volatile
    var y: Float = 0f
        private set

    private var registered = false

    fun start() {
        if (registered || sensorManager == null || gravitySensor == null) return
        try {
            registered = sensorManager.registerListener(
                this,
                gravitySensor,
                SensorManager.SENSOR_DELAY_GAME
            )
        } catch (_: Exception) {
            registered = false
        }
    }

    fun stop() {
        if (!registered) return
        runCatching { sensorManager?.unregisterListener(this) }
        registered = false
        x = 0f
        y = 0f
    }

    override fun onSensorChanged(event: SensorEvent) {
        val normX = (event.values[0] / 9.81f).coerceIn(-1f, 1f)
        val normY = ((event.values[1] - 5.0f) / 9.81f).coerceIn(-1f, 1f)
        x += (-normX - x) * 0.08f
        y += (-normY - y) * 0.08f
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
