package com.holodroned.app.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

enum class Emotion {
    NEUTRAL,
    HAPPY,
    CURIOUS,
    EXCITED,
    CALM,
    SURPRISED
}

enum class MotionStyle(val label: String) {
    NATURAL("Natural"),
    ROBOT("Robot")
}

data class Pose(
    var hop: Float = 0f,
    var floatY: Float = 0f,
    var spin: Float = 0f,
    var bob: Float = 0f,
    var squash: Float = 0f,
    var hipShift: Float = 0f,
    var pelvisTilt: Float = 0f,
    var lean: Float = 0f,
    var twist: Float = 0f,
    var roll: Float = 0f,
    var headPitch: Float = 0f,
    var headYaw: Float = 0f,
    var headRoll: Float = 0f,
    var armPlus: Float = 0f,
    var armMinus: Float = 0f,
    var elbowPlus: Float = 0f,
    var elbowMinus: Float = 0f,
    var swingPlus: Float = 0f,
    var swingMinus: Float = 0f,
    var legPlus: Float = 0f,
    var legMinus: Float = 0f,
    var kneePlus: Float = 0f,
    var kneeMinus: Float = 0f,
    var eyesOpen: Float = 1f,
    var talkOpen: Float = 0f,
    var browLift: Float = 0f,
    var browTilt: Float = 0f,
    var smile: Float = 0f
) {
    fun reset() {
        hop = 0f; floatY = 0f; spin = 0f; bob = 0f; squash = 0f
        hipShift = 0f; pelvisTilt = 0f
        lean = 0f; twist = 0f; roll = 0f
        headPitch = 0f; headYaw = 0f; headRoll = 0f
        armPlus = 0f; armMinus = 0f; elbowPlus = 0f; elbowMinus = 0f
        swingPlus = 0f; swingMinus = 0f
        legPlus = 0f; legMinus = 0f; kneePlus = 0f; kneeMinus = 0f
        eyesOpen = 1f; talkOpen = 0f
        browLift = 0f; browTilt = 0f; smile = 0f
    }
}

enum class Act(val durationSec: Float) {
    WAVE(2.3f),
    GIGGLE(0.95f),
    APPEAR(0.85f),
    CHEER(1.45f),
    OFFER(1.35f),
    LISTEN(20.0f),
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

/**
 * Character brain with granular multi-joint articulation (pelvis, hips, knees, elbows, spine,
 * head, and facial expressions), critically damped spring smoothing, and selectable Natural
 * vs. cute Robot bobble motion styles. Zero per-frame Pose allocations.
 */
class Brain(seed: Long = 7L) {
    companion object {
        const val MAX_YAW = 1.0f
        const val MAX_PITCH = 0.85f
    }

    private val headYaw = Spring1(0f, 11f)
    private val headPitch = Spring1(0f, 11f)
    private val headRoll = Spring1(0f, 12f)
    private val facingSpring = Spring1(0f, 4.5f)
    private val danceAmount = Spring1(0f, 3.8f)

    // Full-body + granular joint + facial expression motion springs
    private val hopSpring = Spring1(0f, 18f)
    private val floatSpring = Spring1(0f, 8f)
    private val bobSpring = Spring1(0f, 14f)
    private val squashSpring = Spring1(0f, 16f)
    private val hipShiftSpring = Spring1(0f, 10f)
    private val pelvisTiltSpring = Spring1(0f, 11f)
    private val leanSpring = Spring1(0f, 11f)
    private val twistSpring = Spring1(0f, 11f)
    private val rollSpring = Spring1(0f, 11f)
    private val armPlusSpring = Spring1(0f, 14f)
    private val armMinusSpring = Spring1(0f, 14f)
    private val elbowPlusSpring = Spring1(0f, 15f)
    private val elbowMinusSpring = Spring1(0f, 15f)
    private val swingPlusSpring = Spring1(0f, 15f)
    private val swingMinusSpring = Spring1(0f, 15f)
    private val legPlusSpring = Spring1(0f, 14f)
    private val legMinusSpring = Spring1(0f, 14f)
    private val kneePlusSpring = Spring1(0f, 16f)
    private val kneeMinusSpring = Spring1(0f, 16f)
    private val eyesSpring = Spring1(1f, 24f)
    private val talkSpring = Spring1(0f, 22f)
    private val browLiftSpring = Spring1(0f, 16f)
    private val browTiltSpring = Spring1(0f, 16f)
    private val smileSpring = Spring1(0f, 14f)

    private val rawPose = Pose()
    private val outPose = Pose()
    private val defaultLook = LookTarget(0f, 0.05f)

    private var rngState: Long = seed or 1L
    private var nextBlink = 1.5
    private var blinkStart: Double? = null
    private var nextGlance = 4.0
    private var glanceEnd = 0.0
    private var glanceTarget: LookTarget? = null

    @Volatile var activeAct: Act? = null; private set
    @Volatile var actStartSec: Double = 0.0; private set
    @Volatile var emotion: Emotion = Emotion.NEUTRAL
    @Volatile var motionStyle: MotionStyle = MotionStyle.NATURAL
    private var emotionUntilSec: Double = 0.0
    var facing: Float = 0f; private set
    private var desiredFacing: Float = 0f

    private fun rand01(): Float {
        var x = rngState
        x = x xor (x ushr 12); x = x xor (x shl 25); x = x xor (x ushr 27)
        rngState = x
        return ((x * 2685821657736338717L) ushr 40).toFloat() / (1L shl 24).toFloat()
    }

    private fun smoothStep(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    fun setEmotion(newEmotion: Emotion, tSec: Double, durationSec: Double = 6.0) {
        emotion = newEmotion
        emotionUntilSec = tSec + durationSec
    }

    fun trigger(act: Act, tSec: Double) {
        if (act == Act.GIGGLE && (activeAct == Act.WAVE || activeAct == Act.APPEAR)) return
        activeAct = act
        actStartSec = tSec
    }

    fun clearAct() { activeAct = null }

    fun appearScale(tSec: Double): Float {
        if (activeAct != Act.APPEAR) return 1f
        val u = ((tSec - actStartSec) / 0.58).toFloat().coerceIn(0f, 1f)
        return 1f - 2f.pow(-8.5f * u) * cos(u * PI.toFloat() * 2.4f)
    }

    fun step(
        tSec: Double,
        dt: Float,
        look: LookTarget?,
        danceStyle: DanceStyle,
        beat: Float?,
        talkAmplitude: Float = 0f,
        listenAmplitude: Float = 0f
    ): Pose {
        val raw = rawPose
        raw.reset()
        val twoPi = 2f * PI.toFloat()
        val isRobot = motionStyle == MotionStyle.ROBOT

        // Decay timed emotion back to NEUTRAL
        if (emotion != Emotion.NEUTRAL && tSec > emotionUntilSec) {
            emotion = Emotion.NEUTRAL
        }

        // Baseline facial expression from active emotion
        when (emotion) {
            Emotion.HAPPY -> { raw.browLift = 0.012f; raw.browTilt = 0.14f; raw.smile = 0.75f }
            Emotion.CURIOUS -> { raw.browLift = 0.018f; raw.browTilt = 0.28f; raw.smile = 0.15f }
            Emotion.EXCITED -> { raw.browLift = 0.026f; raw.browTilt = 0.18f; raw.smile = 1.0f; raw.eyesOpen = 1.15f }
            Emotion.CALM -> { raw.browLift = -0.005f; raw.browTilt = -0.08f; raw.smile = 0.30f; raw.eyesOpen = 0.85f }
            Emotion.SURPRISED -> { raw.browLift = 0.032f; raw.browTilt = 0.0f; raw.smile = 0.0f; raw.eyesOpen = 1.28f }
            Emotion.NEUTRAL -> { raw.browLift = 0f; raw.browTilt = 0f; raw.smile = 0.18f }
        }

        // Idle posture: Natural granular weight-shift vs. classic cute Robot bobble
        val breath = sin((tSec * twoPi / 3.6).toFloat())
        val swaySlow = sin((tSec * twoPi / 7.4).toFloat())
        val microCycle = sin((tSec * twoPi / 5.1).toFloat())

        if (isRobot) {
            // Playful classic robot bobble mode
            raw.squash = breath * 0.018f
            raw.bob = abs(sin((tSec * twoPi / 2.2).toFloat())) * 0.009f
            raw.roll = swaySlow * 0.044f
            raw.pelvisTilt = swaySlow * 0.022f
            raw.twist = sin((tSec * twoPi / 6.0).toFloat()) * 0.040f
            raw.armPlus = 0.11f + breath * 0.04f
            raw.armMinus = 0.11f + breath * 0.04f
            raw.elbowPlus = 0.08f
            raw.elbowMinus = 0.08f
            raw.swingPlus = swaySlow * 0.07f
            raw.swingMinus = -swaySlow * 0.07f
        } else {
            // Natural grounded gait & subtle contrapposto weight shift (minimal side-to-side bobble)
            raw.squash = breath * 0.010f
            raw.bob = breath * 0.0035f
            raw.hipShift = swaySlow * 0.0075f
            raw.pelvisTilt = -swaySlow * 0.020f
            raw.roll = swaySlow * 0.008f
            raw.lean = 0.015f + breath * 0.010f
            raw.twist = sin((tSec * twoPi / 9.2).toFloat()) * 0.024f
            raw.armPlus = 0.06f + breath * 0.022f
            raw.armMinus = 0.06f + breath * 0.022f
            raw.elbowPlus = 0.24f + microCycle * 0.05f
            raw.elbowMinus = 0.24f - microCycle * 0.05f
            raw.swingPlus = swaySlow * 0.032f + microCycle * 0.015f
            raw.swingMinus = -swaySlow * 0.032f - microCycle * 0.015f
            // Soft natural knee flex on the unloaded leg during subtle weight transfer
            raw.kneePlus = max(0f, swaySlow) * 0.09f + 0.03f
            raw.kneeMinus = max(0f, -swaySlow) * 0.09f + 0.03f
            raw.legPlus = -raw.kneePlus * 0.45f
            raw.legMinus = raw.kneeMinus * 0.45f
        }

        // Smooth organic blinking
        if (blinkStart == null && tSec >= nextBlink) blinkStart = tSec
        blinkStart?.let { bs ->
            val bt = (tSec - bs).toFloat()
            if (bt < 0.16f) {
                val u = abs(bt - 0.08f) / 0.08f
                raw.eyesOpen = smoothStep(u).coerceAtLeast(0.06f)
            } else {
                blinkStart = null
                nextBlink = if (rand01() < 0.18f) tSec + 0.28 else tSec + 2.2 + rand01() * 3.5
            }
        }

        // Idle glances
        if (look == null) {
            if (glanceTarget != null && tSec > glanceEnd) glanceTarget = null
            else if (glanceTarget == null && tSec >= nextGlance) {
                glanceTarget = LookTarget(-0.65f + rand01() * 1.3f, -0.12f + rand01() * 0.45f)
                glanceEnd = tSec + 1.3 + rand01() * 1.5
                nextGlance = glanceEnd + 3.2 + rand01() * 3.8
            }
        } else glanceTarget = null

        val target = look ?: glanceTarget ?: defaultLook
        if (abs(target.yaw - facing) > 0.60f) desiredFacing = target.yaw * 0.8f
        else if (look == null && abs(facing) > 0.05f && glanceTarget == null) desiredFacing = 0f
        facing = facingSpring.step(desiredFacing, dt)

        val relYaw = (target.yaw - facing).coerceIn(-MAX_YAW, MAX_YAW)
        val relPitch = target.pitch.coerceIn(-MAX_PITCH * 0.6f, MAX_PITCH)
        raw.headYaw = relYaw
        raw.headPitch = relPitch
        if (!isRobot) {
            // Subtle natural spine follow-through when turning head
            raw.twist += relYaw * 0.14f
        }
        if (target.pitch > MAX_PITCH) raw.lean -= min(0.50f, (target.pitch - MAX_PITCH) * 0.75f)

        // Dance
        val danceTarget = if (beat == null || danceStyle == DanceStyle.NONE || activeAct != null) 0f else 1f
        val dAmt = danceAmount.step(danceTarget, dt)
        if (dAmt > 0.01f && beat != null) applyDance(raw, danceStyle, beat, dAmt, isRobot)

        // Audio-reactive talk pulse + expressive syllable nods & articulated hand gestures
        if (talkAmplitude > 0.02f) {
            val pulse = talkAmplitude.coerceIn(0f, 1f)
            raw.talkOpen = pulse
            raw.squash += pulse * 0.036f
            raw.headPitch -= pulse * 0.09f
            raw.bob += pulse * 0.010f
            raw.browLift += pulse * 0.014f
            raw.smile = max(raw.smile, 0.45f + pulse * 0.35f)
            if (activeAct == null) {
                raw.armPlus += pulse * 0.28f
                raw.armMinus += pulse * 0.22f
                raw.elbowPlus += pulse * 0.45f
                raw.elbowMinus += pulse * 0.38f
            }
        }

        // Active gesture with smooth cubic envelope & multi-joint articulation
        activeAct?.let { act ->
            val elapsed = (tSec - actStartSec).toFloat()
            if (elapsed >= act.durationSec) {
                activeAct = null
            } else {
                val u = (elapsed / act.durationSec).coerceIn(0f, 1f)
                val inOut = smoothStep(min(u * 5.5f, (1f - u) * 5.5f))
                when (act) {
                    Act.WAVE -> {
                        raw.armPlus = 2.45f * inOut
                        raw.elbowPlus = 0.65f * inOut
                        raw.swingPlus = sin(elapsed * twoPi * 2.5f) * 0.38f * inOut
                        raw.headRoll += 0.16f * inOut
                        raw.hipShift += 0.008f * inOut
                        if (u < 0.20f) {
                            val hopU = sin((u / 0.20f) * PI.toFloat())
                            raw.hop += hopU * 0.055f
                            raw.kneePlus += hopU * 0.22f
                            raw.kneeMinus += hopU * 0.22f
                        }
                        raw.eyesOpen = max(raw.eyesOpen, 0.92f - 0.35f * inOut)
                        raw.browLift = 0.016f * inOut; raw.smile = 0.85f * inOut
                    }
                    Act.GIGGLE -> {
                        raw.squash += sin(u * PI.toFloat() * 5f) * (1f - u) * 0.10f
                        raw.hop += sin(u * PI.toFloat()) * 0.080f
                        raw.headRoll += sin(u * PI.toFloat() * 4f) * 0.16f * (1f - u)
                        raw.eyesOpen = 0.35f
                        raw.armPlus += 0.55f * inOut; raw.armMinus += 0.55f * inOut
                        raw.elbowPlus += 0.72f * inOut; raw.elbowMinus += 0.72f * inOut
                        raw.kneePlus += 0.18f * inOut; raw.kneeMinus += 0.18f * inOut
                        raw.browLift = 0.022f; raw.smile = 1.0f
                    }
                    Act.APPEAR -> {
                        raw.squash -= sin(u * PI.toFloat()) * 0.13f
                        val lift = 1.65f * sin(u * PI.toFloat())
                        raw.armPlus += lift; raw.armMinus += lift
                        raw.elbowPlus += 0.45f * inOut; raw.elbowMinus += 0.45f * inOut
                        raw.browLift = 0.024f * inOut; raw.smile = 0.8f * inOut
                    }
                    Act.CHEER -> {
                        raw.armPlus = 2.60f * inOut; raw.armMinus = 2.60f * inOut
                        raw.elbowPlus = 0.30f * inOut; raw.elbowMinus = 0.30f * inOut
                        val bounce = abs(sin(u * PI.toFloat() * 3f))
                        raw.hop += bounce * 0.058f
                        raw.kneePlus += (1f - bounce) * 0.24f * inOut
                        raw.kneeMinus += (1f - bounce) * 0.24f * inOut
                        raw.headPitch -= 0.22f * inOut
                        raw.browLift = 0.026f * inOut; raw.smile = 1.0f * inOut
                    }
                    Act.OFFER -> {
                        raw.swingPlus = -1.35f * inOut; raw.swingMinus = -1.35f * inOut
                        raw.armPlus = 0.28f * inOut; raw.armMinus = 0.28f * inOut
                        raw.elbowPlus = 0.65f * inOut; raw.elbowMinus = 0.65f * inOut
                        raw.headPitch -= 0.35f * inOut; raw.lean -= 0.08f * inOut
                        raw.browLift = 0.015f * inOut; raw.smile = 0.7f * inOut
                    }
                    Act.LISTEN -> {
                        val enter = smoothStep(min(1f, elapsed * 3.8f))
                        val mic = listenAmplitude.coerceIn(0f, 1f)
                        raw.floatY += (0.018f + sin(elapsed * 3.4f) * 0.006f + mic * 0.014f) * enter
                        raw.lean = (0.24f + mic * 0.08f) * enter
                        raw.armPlus = (1.95f + mic * 0.16f) * enter
                        raw.elbowPlus = (0.95f + mic * 0.12f) * enter
                        raw.swingPlus = (-0.52f + sin(elapsed * 4.2f) * 0.07f) * enter
                        raw.armMinus = (0.36f + mic * 0.18f) * enter
                        raw.elbowMinus = (0.38f + mic * 0.15f) * enter
                        raw.swingMinus = 0.16f * enter
                        raw.headRoll = (0.22f + sin(elapsed * 2.1f) * 0.05f - mic * 0.08f) * enter
                        raw.headPitch = (-0.08f + sin(elapsed * 7.5f) * 0.07f * mic + mic * 0.14f) * enter
                        raw.twist = (-0.14f) * enter
                        raw.eyesOpen = 1.20f + mic * 0.18f
                        raw.browLift = (0.022f + mic * 0.012f) * enter
                        raw.browTilt = 0.24f * enter
                        raw.squash += mic * 0.050f
                        raw.bob += mic * 0.014f
                        raw.talkOpen = 0.12f + mic * 0.45f
                    }
                    Act.THINK -> {
                        val enter = smoothStep(min(1f, elapsed * 3.2f))
                        raw.floatY += (0.024f + sin(elapsed * 2.6f) * 0.008f) * enter
                        raw.headYaw = (0.28f + sin(elapsed * 1.4f) * 0.14f) * enter
                        raw.headPitch = (-0.16f + cos(elapsed * 1.8f) * 0.07f) * enter
                        raw.headRoll = (-0.14f) * enter
                        raw.roll += sin(elapsed * 2.2f) * 0.045f * enter
                        raw.armPlus = 1.45f * enter
                        raw.elbowPlus = 1.15f * enter
                        raw.swingPlus = -0.82f * enter
                        raw.armMinus = 0.30f * enter
                        raw.elbowMinus = 0.42f * enter
                        raw.eyesOpen = 0.72f
                        raw.browLift = 0.010f * enter
                        raw.browTilt = -0.22f * enter
                    }
                    Act.NAP -> {
                        raw.eyesOpen = 0.08f
                        raw.headPitch = 0.32f * inOut
                        raw.lean = 0.10f * inOut
                        raw.squash = breath * 0.022f
                        raw.kneePlus = 0.12f * inOut; raw.kneeMinus = 0.12f * inOut
                        raw.browLift = -0.010f * inOut
                    }
                }
            }
        }

        // Critically damped spring pass written into pre-allocated outPose
        outPose.hop = hopSpring.step(raw.hop, dt)
        outPose.floatY = floatSpring.step(raw.floatY, dt)
        outPose.spin = raw.spin
        outPose.bob = bobSpring.step(raw.bob, dt)
        outPose.squash = squashSpring.step(raw.squash, dt)
        outPose.hipShift = hipShiftSpring.step(raw.hipShift, dt)
        outPose.pelvisTilt = pelvisTiltSpring.step(raw.pelvisTilt, dt)
        outPose.lean = leanSpring.step(raw.lean, dt)
        outPose.twist = twistSpring.step(raw.twist, dt)
        outPose.roll = rollSpring.step(raw.roll, dt)
        outPose.headPitch = headPitch.step(raw.headPitch, dt)
        outPose.headYaw = headYaw.step(raw.headYaw, dt)
        outPose.headRoll = headRoll.step(raw.headRoll, dt)
        outPose.armPlus = armPlusSpring.step(raw.armPlus, dt)
        outPose.armMinus = armMinusSpring.step(raw.armMinus, dt)
        outPose.elbowPlus = elbowPlusSpring.step(raw.elbowPlus, dt)
        outPose.elbowMinus = elbowMinusSpring.step(raw.elbowMinus, dt)
        outPose.swingPlus = swingPlusSpring.step(raw.swingPlus, dt)
        outPose.swingMinus = swingMinusSpring.step(raw.swingMinus, dt)
        outPose.legPlus = legPlusSpring.step(raw.legPlus, dt)
        outPose.legMinus = legMinusSpring.step(raw.legMinus, dt)
        outPose.kneePlus = kneePlusSpring.step(raw.kneePlus, dt)
        outPose.kneeMinus = kneeMinusSpring.step(raw.kneeMinus, dt)
        outPose.eyesOpen = eyesSpring.step(raw.eyesOpen, dt)
        outPose.talkOpen = talkSpring.step(raw.talkOpen, dt)
        outPose.browLift = browLiftSpring.step(raw.browLift, dt)
        outPose.browTilt = browTiltSpring.step(raw.browTilt, dt)
        outPose.smile = smileSpring.step(raw.smile, dt)
        return outPose
    }

    private fun applyDance(p: Pose, style: DanceStyle, beat: Float, a: Float, isRobot: Boolean) {
        val ph = beat % 1f
        val bar2 = (beat / 2f) % 1f
        val pulse = sin(ph * PI.toFloat())
        val side = if (beat.toInt() % 2 == 0) 1f else -1f
        val twoPi = 2f * PI.toFloat()
        val rollScale = if (isRobot) 1.0f else 0.45f
        p.smile = max(p.smile, 0.7f * a)
        p.browLift += 0.012f * pulse * a

        when (style) {
            DanceStyle.BOUNCE -> {
                p.hop += 0.045f * pulse * a
                p.squash += ((1f - pulse) * 0.045f - 0.015f) * a
                p.kneePlus += (1f - pulse) * 0.28f * a
                p.kneeMinus += (1f - pulse) * 0.28f * a
                p.armPlus += (if (side > 0) 1.85f else 0.45f) * pulse * a
                p.armMinus += (if (side < 0) 1.85f else 0.45f) * pulse * a
                p.elbowPlus += (0.45f + 0.35f * pulse) * a
                p.elbowMinus += (0.45f + 0.35f * pulse) * a
                p.hipShift += 0.012f * side * pulse * a
                p.headRoll += 0.09f * side * rollScale * a
                p.headPitch += 0.07f * pulse * a
            }
            DanceStyle.SWAY -> {
                val s = sin(bar2 * twoPi)
                p.hipShift += 0.018f * s * a
                p.pelvisTilt -= 0.07f * s * a
                p.roll += 0.12f * s * rollScale * a
                p.twist += 0.22f * s * a
                p.armPlus += (0.90f + 0.45f * s) * a
                p.armMinus += (0.90f - 0.45f * s) * a
                p.elbowPlus += (0.50f + 0.25f * s) * a
                p.elbowMinus += (0.50f - 0.25f * s) * a
                // Natural alternating stride & knee bend
                p.legPlus += max(0f, s) * 0.28f * a
                p.kneePlus += max(0f, s) * 0.36f * a
                p.legMinus += max(0f, -s) * 0.28f * a
                p.kneeMinus += max(0f, -s) * 0.36f * a
                p.bob += 0.012f * pulse * a
                p.headRoll -= 0.07f * s * rollScale * a
            }
            DanceStyle.SPIN -> {
                p.hop += 0.030f * pulse * a
                p.armPlus += 1.35f * a; p.armMinus += 1.35f * a
                p.elbowPlus += 0.40f * a; p.elbowMinus += 0.40f * a
                p.swingPlus -= 0.38f * a; p.swingMinus -= 0.38f * a
                p.kneePlus += (1f - pulse) * 0.18f * a
                p.kneeMinus += (1f - pulse) * 0.18f * a
                val cycle = beat % 8f
                if (cycle >= 6f) {
                    val u = (cycle - 6f) / 2f
                    val e = u * u * (3f - 2f * u)
                    p.spin += e * twoPi * a
                    p.armPlus += sin(u * PI.toFloat()) * a; p.armMinus += sin(u * PI.toFloat()) * a
                } else p.roll += 0.06f * side * rollScale * a
            }
            DanceStyle.ROBOT -> {
                val snap = smoothStep(min(1f, ph * 5f)) * a
                when (beat.toInt() % 4) {
                    0 -> { p.armPlus += 1.55f * snap; p.elbowPlus += 0.95f * snap; p.armMinus += 0.25f * snap; p.headRoll += 0.24f * snap }
                    1 -> { p.armPlus += 0.25f * snap; p.armMinus += 1.55f * snap; p.elbowMinus += 0.95f * snap; p.headRoll -= 0.24f * snap }
                    2 -> { p.armPlus += 1.55f * snap; p.armMinus += 1.55f * snap; p.elbowPlus += 0.70f * snap; p.elbowMinus += 0.70f * snap }
                    else -> { p.armPlus += 0.65f * snap; p.armMinus += 0.65f * snap; p.headRoll += 0.18f * snap }
                }
                p.twist += 0.7f * p.headRoll; p.bob += 0.018f * pulse * a
            }
            DanceStyle.FLOAT -> {
                p.floatY += (sin(beat * PI.toFloat() * 0.5f) * 0.048f + 0.048f) * a + 0.035f * a
                p.armPlus += (1.15f + sin(ph * twoPi) * 0.45f) * a
                p.armMinus += (1.15f + sin(ph * twoPi) * 0.45f) * a
                p.elbowPlus += 0.35f * a; p.elbowMinus += 0.35f * a
                p.kneePlus += 0.22f * a; p.kneeMinus += 0.16f * a
                p.roll += sin(beat * PI.toFloat() * 0.5f) * 0.09f * rollScale * a
            }
            DanceStyle.NONE -> Unit
        }
    }
}
