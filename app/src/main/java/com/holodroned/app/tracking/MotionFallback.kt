package com.holodroned.app.tracking

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.holodroned.app.core.Vec3
import kotlin.math.abs
import kotlin.math.sqrt

class MotionFallback(
    context: Context,
    private val onFlatChanged: (Boolean) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gravitySensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var gravity: Vec3? = null
    private var baseline: Vec3? = null
    var isFlat: Boolean = false; private set

    fun start() { gravitySensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) } }
    fun stop() { sensorManager.unregisterListener(this) }

    /** Gimbal-style spatial re-zero: locks the device's current orientation as the neutral center. */
    fun recenter() {
        gravity?.let { baseline = it.normalized() }
    }

    fun tiltEye(neutral: Vec3): Vec3 {
        val g = gravity ?: return neutral
        val b = baseline ?: return neutral
        if (g.length() < 0.1f || b.length() < 0.1f) return neutral
        return rotateFromTo(b.normalized(), g.normalized(), neutral)
    }

    private fun rotateFromTo(from: Vec3, to: Vec3, v: Vec3): Vec3 {
        val d = (from dot to).coerceIn(-1f, 1f)
        if (d > 0.9999f) return v
        val axis = from cross to
        val s = sqrt((1f + d) * 2f).coerceAtLeast(1e-5f)
        val invS = 1f / s
        val qv = Vec3(axis.x * invS, axis.y * invS, axis.z * invS)
        val qw = s * 0.5f
        val t = (qv cross v) * 2f
        return v + t * qw + (qv cross t)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val raw = Vec3(event.values[0], event.values[1], event.values[2])
        val g = raw.normalized()
        gravity = g
        val b = baseline
        baseline = if (b == null) g else (b + (g - b) * 0.004f).normalized()
        val nextFlat = when {
            !isFlat && abs(g.z) > 0.82f -> true
            isFlat && abs(g.z) < 0.70f -> false
            else -> isFlat
        }
        if (nextFlat != isFlat) { isFlat = nextFlat; onFlatChanged(nextFlat) }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
