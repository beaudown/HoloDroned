package com.holodroned.app.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

data class Pose(
    var hop: Float = 0f,
    var floatY: Float = 0f,
    var spin: Float = 0f,
    var bob: Float = 0f,
    var squash: Float = 0f,
    var lean: Float = 0f,
    var twist: Float = 0f,
    var roll: Float = 0f,
    var headPitch: Float = 0f,
    var headYaw: Float = 0f,
    var headRoll: Float = 0f,
    var armPlus: Float = 0f,
    var armMinus: Float = 0f,
    var swingPlus: Float = 0f,
    var swingMinus: Float = 0f,
    var legPlus: Float = 0f,
    var legMinus: Float = 0f,
    var eyesOpen: Float = 1f,
    var talkOpen: Float = 0f
)

enum class Act(val durationSec: Float) {
    WAVE(2.3f),
    GIGGLE(0.9f),
    APPEAR(0.8f),
    CHEER(1.4f),
    OFFER(1.3f),
    LISTEN(15.0f),
    THINK(15.0f),
    NAP(1500.0f)
}

enum class DanceStyle(val label: String) {
    NONE("Off"),
    BOUNCE("Bounce"),
    SWAY("Sway"),
    SPIN("Spin"),
    ROBOT("Robot"),
    FLOAT("Float")
}

data class LookTarget(val yaw: Float, val pitch: Float)

class Brain(seed: Long = 7L) {
    companion object {
        const val MAX_YAW = 1.0f
        const val MAX_PITCH = 0.85f
    }

    private val headYaw = Spring1(0f, 10f)
    private val headPitch = Spring1(0f, 10f)
    private val facingSpring = Spring1(0f, 4f)
    private val danceAmount = Spring1(0f, 3f)

    private var rngState: Long = seed or 1L
    private var nextBlink = 1.5
    private var blinkStart: Double? = null
    private var nextGlance = 4.0
    private var glanceEnd = 0.0
    private var glanceTarget: LookTarget? = null

    @Volatile var activeAct: Act? = null; private set
    @Volatile var actStartSec: Double = 0.0; private set
    var facing: Float = 0f; private set
    private var desiredFacing: Float = 0f

    private fun rand01(): Float {
        var x = rngState
        x = x xor (x ushr 12); x = x xor (x shl 25); x = x xor (x ushr 27)
        rngState = x
        return ((x * 2685821657736338717L) ushr 40).toFloat() / (1L shl 24).toFloat()
    }

    fun trigger(act: Act, tSec: Double) {
        if (act == Act.GIGGLE && (activeAct == Act.WAVE || activeAct == Act.APPEAR)) return
        activeAct = act
        actStartSec = tSec
    }

    fun clearAct() { activeAct = null }

    fun appearScale(tSec: Double): Float {
        if (activeAct != Act.APPEAR) return 1f
        val u = ((tSec - actStartSec) / 0.55).toFloat().coerceIn(0f, 1f)
        return 1f - 2f.pow(-9f * u) * cos(u * PI.toFloat() * 2.6f)
    }

    fun step(
        tSec: Double,
        dt: Float,
        look: LookTarget?,
        danceStyle: DanceStyle,
        beat: Float?,
        talkAmplitude: Float = 0f
    ): Pose {
        val p = Pose()
        val twoPi = 2f * PI.toFloat()

        // Breathing
        val breath = sin((tSec * twoPi / 3.6).toFloat())
        p.squash = breath * 0.012f
        p.bob = breath * 0.004f

        // Blinking
        if (blinkStart == null && tSec >= nextBlink) blinkStart = tSec
        blinkStart?.let { bs ->
            val bt = (tSec - bs).toFloat()
            if (bt < 0.16f) p.eyesOpen = abs(bt - 0.08f) / 0.08f
            else {
                blinkStart = null
                nextBlink = if (rand01() < 0.18f) tSec + 0.28 else tSec + 2.2 + rand01() * 3.5
            }
        }

        // Idle glances
        if (look == null) {
            if (glanceTarget != null && tSec > glanceEnd) glanceTarget = null
            else if (glanceTarget == null && tSec >= nextGlance) {
                glanceTarget = LookTarget(-0.7f + rand01() * 1.4f, -0.15f + rand01() * 0.50f)
                glanceEnd = tSec + 1.2 + rand01() * 1.5
                nextGlance = glanceEnd + 3.5 + rand01() * 4.0
            }
        } else glanceTarget = null

        val target = look ?: glanceTarget ?: LookTarget(0f, 0.05f)
        if (abs(target.yaw - facing) > 0.65f) desiredFacing = target.yaw * 0.8f
        else if (look == null && abs(facing) > 0.05f && glanceTarget == null) desiredFacing = 0f
        facing = facingSpring.step(desiredFacing, dt)

        val relYaw = (target.yaw - facing).coerceIn(-MAX_YAW, MAX_YAW)
        val relPitch = target.pitch.coerceIn(-MAX_PITCH * 0.6f, MAX_PITCH)
        p.headYaw = headYaw.step(relYaw, dt)
        p.headPitch = headPitch.step(relPitch, dt)
        if (target.pitch > MAX_PITCH) p.lean -= min(0.55f, (target.pitch - MAX_PITCH) * 0.8f)

        // Dance
        val danceTarget = if (beat == null || danceStyle == DanceStyle.NONE || activeAct != null) 0f else 1f
        val dAmt = danceAmount.step(danceTarget, dt)
        if (dAmt > 0.01f && beat != null) applyDance(p, danceStyle, beat, dAmt)

        // Talk pulse (audio-reactive jaw/head/squash)
        if (talkAmplitude > 0.02f) {
            val pulse = talkAmplitude.coerceIn(0f, 1f)
            p.talkOpen = pulse
            p.squash += pulse * 0.045f
            p.headPitch -= pulse * 0.08f
            p.bob += pulse * 0.012f
        }

        // Active gesture
        activeAct?.let { act ->
            val elapsed = (tSec - actStartSec).toFloat()
            if (elapsed >= act.durationSec) {
                activeAct = null
            } else {
                val u = (elapsed / act.durationSec).coerceIn(0f, 1f)
                val inOut = min(1f, min(u * 6f, (1f - u) * 6f))
                when (act) {
                    Act.WAVE -> {
                        p.armPlus = 2.65f * inOut
                        p.swingPlus = sin(elapsed * twoPi * 2.6f) * 0.38f * inOut
                        p.headRoll += 0.2f * inOut
                        if (u < 0.18f) p.hop += sin((u / 0.18f) * PI.toFloat()) * 0.06f
                        p.eyesOpen = max(p.eyesOpen, 0.9f - 0.5f * inOut)
                    }
                    Act.GIGGLE -> {
                        p.squash += sin(u * PI.toFloat() * 5f) * (1f - u) * 0.12f
                        p.hop += sin(u * PI.toFloat()) * 0.09f
                        p.headRoll += sin(u * PI.toFloat() * 4f) * 0.18f * (1f - u)
                        p.eyesOpen = 0.35f
                        p.armPlus += 0.6f * inOut; p.armMinus += 0.6f * inOut
                    }
                    Act.APPEAR -> {
                        p.squash -= sin(u * PI.toFloat()) * 0.15f
                        val lift = 1.8f * sin(u * PI.toFloat())
                        p.armPlus += lift; p.armMinus += lift
                    }
                    Act.CHEER -> {
                        p.armPlus = 2.7f * inOut; p.armMinus = 2.7f * inOut
                        p.hop += abs(sin(u * PI.toFloat() * 3f)) * 0.05f
                        p.headPitch -= 0.25f * inOut
                    }
                    Act.OFFER -> {
                        p.swingPlus = -1.5f * inOut; p.swingMinus = -1.5f * inOut
                        p.armPlus = 0.25f * inOut; p.armMinus = 0.25f * inOut
                        p.headPitch -= 0.4f * inOut; p.lean -= 0.1f * inOut
                    }
                    Act.LISTEN -> {
                        p.lean += 0.14f
                        p.headRoll += 0.18f
                        p.eyesOpen = 1.08f
                    }
                    Act.THINK -> {
                        p.headYaw = 0.35f
                        p.headPitch = 0.22f
                        p.roll += sin(elapsed * 2.2f) * 0.06f
                        p.armPlus = 0.7f
                    }
                    Act.NAP -> {
                        p.eyesOpen = 0.08f
                        p.headPitch = 0.35f
                        p.lean = 0.12f
                        p.squash = breath * 0.025f
                    }
                }
            }
        }
        return p
    }

    private fun applyDance(p: Pose, style: DanceStyle, beat: Float, a: Float) {
        val ph = beat % 1f
        val bar2 = (beat / 2f) % 1f
        val pulse = sin(ph * PI.toFloat())
        val side = if (beat.toInt() % 2 == 0) 1f else -1f
        val twoPi = 2f * PI.toFloat()

        when (style) {
            DanceStyle.BOUNCE -> {
                p.hop += 0.05f * pulse * a
                p.squash += ((1f - pulse) * 0.05f - 0.02f) * a
                p.armPlus += (if (side > 0) 2.2f else 0.5f) * pulse * a
                p.armMinus += (if (side < 0) 2.2f else 0.5f) * pulse * a
                p.headRoll += 0.12f * side * a; p.headPitch += 0.08f * pulse * a
            }
            DanceStyle.SWAY -> {
                val s = sin(bar2 * twoPi)
                p.roll += 0.16f * s * a; p.twist += 0.25f * s * a
                p.armPlus += (1.1f + 0.5f * s) * a; p.armMinus += (1.1f - 0.5f * s) * a
                p.legPlus += max(0f, s) * 0.3f * a; p.legMinus += max(0f, -s) * 0.3f * a
                p.bob += 0.015f * pulse * a; p.headRoll -= 0.1f * s * a
            }
            DanceStyle.SPIN -> {
                p.hop += 0.03f * pulse * a
                p.armPlus += 1.4f * a; p.armMinus += 1.4f * a
                p.swingPlus -= 0.4f * a; p.swingMinus -= 0.4f * a
                val cycle = beat % 8f
                if (cycle >= 6f) {
                    val u = (cycle - 6f) / 2f
                    val e = u * u * (3f - 2f * u)
                    p.spin += e * twoPi * a
                    p.armPlus += sin(u * PI.toFloat()) * a; p.armMinus += sin(u * PI.toFloat()) * a
                } else p.roll += 0.08f * side * a
            }
            DanceStyle.ROBOT -> {
                val snap = min(1f, ph * 6f) * a
                when (beat.toInt() % 4) {
                    0 -> { p.armPlus += 1.6f * snap; p.armMinus += 0.2f * snap; p.headRoll += 0.3f * snap }
                    1 -> { p.armPlus += 0.2f * snap; p.armMinus += 1.6f * snap; p.headRoll -= 0.3f * snap }
                    2 -> { p.armPlus += 1.6f * snap; p.armMinus += 1.6f * snap }
                    else -> { p.armPlus += 0.6f * snap; p.armMinus += 0.6f * snap; p.headRoll += 0.2f * snap }
                }
                p.twist += 0.8f * p.headRoll; p.bob += 0.02f * pulse * a
            }
            DanceStyle.FLOAT -> {
                p.floatY += (sin(beat * PI.toFloat() * 0.5f) * 0.05f + 0.05f) * a + 0.04f * a
                p.armPlus += (1.2f + sin(ph * twoPi) * 0.6f) * a
                p.armMinus += (1.2f + sin(ph * twoPi) * 0.6f) * a
                p.roll += sin(beat * PI.toFloat() * 0.5f) * 0.12f * a
            }
            DanceStyle.NONE -> Unit
        }
    }
}
