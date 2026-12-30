package com.holodroned.app.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp

enum class TrackingPreset(val label: String, val minCutoff: Float, val beta: Float) {
    STEADY("Steady", 0.5f, 0.25f),
    BALANCED("Balanced", 0.7f, 0.45f),
    RESPONSIVE("Responsive", 1.2f, 0.9f)
}

enum class TrackingSource(val label: String) {
    CAMERA("Eye Camera"),
    TILT("Tilt Sensor"),
    DRAG("Drag Orbit")
}

class OneEuro(
    var minCutoff: Float = 1.0f,
    var beta: Float = 0.7f,
    private val dCutoff: Float = 1.0f
) {
    private var prevX: Float? = null
    private var dx: Float = 0f
    private var lastT: Double? = null

    private fun alpha(cutoff: Float, dt: Float): Float {
        val tau = 1f / (2f * PI.toFloat() * cutoff)
        return 1f / (1f + tau / dt)
    }

    fun filter(value: Float, tSec: Double): Float {
        val px = prevX
        val lt = lastT
        if (px == null || lt == null) {
            prevX = value; dx = 0f; lastT = tSec
            return value
        }
        val dt = (tSec - lt).toFloat().coerceAtLeast(1e-3f)
        val rawDx = (value - px) / dt
        dx += alpha(dCutoff, dt) * (rawDx - dx)
        val cutoff = minCutoff + beta * abs(dx)
        val nx = px + alpha(cutoff, dt) * (value - px)
        prevX = nx; lastT = tSec
        return nx
    }

    fun reset() { prevX = null; dx = 0f; lastT = null }
}

class OneEuro3(minCutoff: Float = 0.7f, beta: Float = 0.45f) {
    private val fx = OneEuro(minCutoff, beta)
    private val fy = OneEuro(minCutoff, beta)
    private val fz = OneEuro(minCutoff * 0.5f, beta * 0.5f)

    fun applyPreset(preset: TrackingPreset) {
        fx.minCutoff = preset.minCutoff; fx.beta = preset.beta
        fy.minCutoff = preset.minCutoff; fy.beta = preset.beta
        fz.minCutoff = preset.minCutoff * 0.5f; fz.beta = preset.beta * 0.5f
    }

    fun filter(v: Vec3, tSec: Double): Vec3 =
        Vec3(fx.filter(v.x, tSec), fy.filter(v.y, tSec), fz.filter(v.z, tSec))

    fun reset() { fx.reset(); fy.reset(); fz.reset() }
}

class Spring1(var value: Float = 0f, var omega: Float = 9f) {
    var velocity: Float = 0f
    fun step(target: Float, dtRaw: Float): Float {
        val dt = dtRaw.coerceIn(0f, 0.1f)
        val x = value - target
        val e = exp(-omega * dt)
        val temp = (velocity + x * omega) * dt
        velocity = (velocity - temp * omega) * e
        value = target + (x + temp) * e
        return value
    }
}

class Spring3(initial: Vec3 = Vec3.ZERO, omega: Float = 9f) {
    private val sx = Spring1(initial.x, omega)
    private val sy = Spring1(initial.y, omega)
    private val sz = Spring1(initial.z, omega)
    val value: Vec3 get() = Vec3(sx.value, sy.value, sz.value)
    fun step(target: Vec3, dt: Float): Vec3 =
        Vec3(sx.step(target.x, dt), sy.step(target.y, dt), sz.step(target.z, dt))
}
