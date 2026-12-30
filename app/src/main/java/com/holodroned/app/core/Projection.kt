package com.holodroned.app.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec2(val x: Float, val y: Float)

data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    operator fun unaryMinus() = Vec3(-x, -y, -z)

    infix fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
    infix fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )

    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun normalized(): Vec3 {
        val len = length().coerceAtLeast(1e-6f)
        return Vec3(x / len, y / len, z / len)
    }

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
    }
}

data class Surface(
    val origin: Vec3,
    val right: Vec3,
    val up: Vec3
) {
    val width: Float = right.length()
    val height: Float = up.length()
    val vr: Vec3 = right.normalized()
    val vu: Vec3 = up.normalized()
    val normal: Vec3 = (right cross up).normalized()

    fun point(u: Float, v: Float): Vec3 = origin + right * u + up * v
    fun distance(p: Vec3): Float = (p - origin) dot normal

    fun hit(eye: Vec3, p: Vec3): Vec2? {
        val dir = p - eye
        val denom = dir dot normal
        if (abs(denom) < 1e-9f) return null
        val t = ((origin - eye) dot normal) / denom
        val q = eye + dir * t - origin
        return Vec2((q dot vr) / width, (q dot vu) / height)
    }
}

data class OffAxisCamera(
    val projection: DoubleArray,
    val modelMatrix: DoubleArray
)

object OffAxis {
    const val MIN_DISTANCE = 0.05f
    const val DEFAULT_NEAR = 0.01
    const val DEFAULT_FAR = 4.0

    fun compute(
        surface: Surface,
        rawEye: Vec3,
        near: Double = DEFAULT_NEAR,
        far: Double = DEFAULT_FAR
    ): OffAxisCamera {
        val vn = surface.normal
        val d0 = surface.distance(rawEye)
        val eye = if (d0 < MIN_DISTANCE) rawEye + vn * (MIN_DISTANCE - d0) else rawEye

        val pa = surface.origin
        val pb = surface.origin + surface.right
        val pc = surface.origin + surface.up

        val va = pa - eye
        val vb = pb - eye
        val vc = pc - eye

        val d = (-(va dot vn)).coerceAtLeast(MIN_DISTANCE).toDouble()
        val l = (surface.vr dot va) * near / d
        val r = (surface.vr dot vb) * near / d
        val b = (surface.vu dot va) * near / d
        val t = (surface.vu dot vc) * near / d

        val proj = DoubleArray(16)
        proj[0] = (2.0 * near) / (r - l)
        proj[5] = (2.0 * near) / (t - b)
        proj[8] = (r + l) / (r - l)
        proj[9] = (t + b) / (t - b)
        proj[10] = -(far + near) / (far - near)
        proj[11] = -1.0
        proj[14] = -(2.0 * far * near) / (far - near)

        val model = DoubleArray(16)
        model[0] = surface.vr.x.toDouble(); model[1] = surface.vr.y.toDouble(); model[2] = surface.vr.z.toDouble()
        model[4] = surface.vu.x.toDouble(); model[5] = surface.vu.y.toDouble(); model[6] = surface.vu.z.toDouble()
        model[8] = vn.x.toDouble();         model[9] = vn.y.toDouble();         model[10] = vn.z.toDouble()
        model[12] = eye.x.toDouble();       model[13] = eye.y.toDouble();       model[14] = eye.z.toDouble()
        model[15] = 1.0

        return OffAxisCamera(proj, model)
    }
}

enum class Presentation { STAGE, WELL, DIORAMA }

data class StageSurfaces(
    val presentation: Presentation,
    val upper: Surface?,
    val lower: Surface
)

object DisplayLayout {
    fun upperDirection(hingeDegrees: Float): Vec3 {
        val a = hingeDegrees * PI.toFloat() / 180f
        return Vec3(0f, sin(a), cos(a))
    }

    fun stage(
        hingeDegrees: Float,
        upperSizeMeters: Vec2,
        lowerSizeMeters: Vec2,
        gapMeters: Float = 0f
    ): StageSurfaces {
        val u = upperDirection(hingeDegrees)
        val upperS = Surface(
            origin = Vec3(-upperSizeMeters.x * 0.5f, 0f, 0f) + u * gapMeters,
            right = Vec3(upperSizeMeters.x, 0f, 0f),
            up = u * upperSizeMeters.y
        )
        val lowerS = Surface(
            origin = Vec3(-lowerSizeMeters.x * 0.5f, 0f, gapMeters + lowerSizeMeters.y),
            right = Vec3(lowerSizeMeters.x, 0f, 0f),
            up = Vec3(0f, 0f, -lowerSizeMeters.y)
        )
        return StageSurfaces(Presentation.STAGE, upperS, lowerS)
    }

    fun window(sizeMeters: Vec2, presentation: Presentation): StageSurfaces {
        val surf = Surface(
            origin = Vec3(-sizeMeters.x * 0.5f, -sizeMeters.y * 0.5f, 0f),
            right = Vec3(sizeMeters.x, 0f, 0f),
            up = Vec3(0f, sizeMeters.y, 0f)
        )
        return StageSurfaces(presentation, null, surf)
    }
}
