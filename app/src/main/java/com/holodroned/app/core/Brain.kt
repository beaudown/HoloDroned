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
    var pelvisYaw: Float = 0f,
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
        hipShift = 0f; pelvisTilt = 0f; pelvisYaw = 0f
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
    WAVE(2.35f),
    GIGGLE(1.00f),
    APPEAR(0.90f),
    CHEER(1.50f),
    OFFER(1.40f),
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
 * v9.0 Organic Character Brain:
 * - Layered inharmonic breathing, true contrapposto hip shift into the planted leg,
 *   pelvis-vs-torso counter-rotation, phase-lagged elbow follow-through, subtle head
 *   micro-saccades, and soft anticipation/settle envelopes in NATURAL mode.
 * - Distinct snappy playful bobble kinematics preserved in ROBOT mode.
 */
class Brain(seed: Long = 7L) {
    companion object {
        const val MAX_YAW = 1.0f
        const val MAX_PITCH = 0.85f
    }

    private val headYaw = Spring1(0f, 10.5f)
    private val headPitch = Spring1(0f, 10.5f)
    private val headRoll = Spring1(0f, 11.5f)
    private val facingSpring = Spring1(0f, 4.2f)
    private val danceAmount = Spring1(0f, 3.6f)

    // Full-body + granular joint + facial expression motion springs
    private val hopSpring = Spring1(0f, 17f)
    private val floatSpring = Spring1(0f, 7.5f)
    private val bobSpring = Spring1(0f, 13f)
    private val squashSpring = Spring1(0f, 15f)
    private val hipShiftSpring = Spring1(0f, 8.5f)
    private val pelvisTiltSpring = Spring1(0f, 9.5f)
    private val pelvisYawSpring = Spring1(0f, 9.5f)
    private val leanSpring = Spring1(0f, 10f)
    private val twistSpring = Spring1(0f, 10f)
    private val rollSpring = Spring1(0f, 10.5f)
    private val armPlusSpring = Spring1(0f, 12.5f)
    private val armMinusSpring = Spring1(0f, 12.5f)
    private val elbowPlusSpring = Spring1(0f, 11.5f)
    private val elbowMinusSpring = Spring1(0f, 11.5f)
    private val swingPlusSpring = Spring1(0f, 12.5f)
    private val swingMinusSpring = Spring1(0f, 12.5f)
    private val legPlusSpring = Spring1(0f, 13f)
    private val legMinusSpring = Spring1(0f, 13f)
    private val kneePlusSpring = Spring1(0f, 14.5f)
    private val kneeMinusSpring = Spring1(0f, 14.5f)
    private val eyesSpring = Spring1(1f, 25f)
    private val talkSpring = Spring1(0f, 22f)
    private val browLiftSpring = Spring1(0f, 15f)
    private val browTiltSpring = Spring1(0f, 15f)
    private val smileSpring = Spring1(0f, 13f)

    private val rawPose = Pose()
    private val outPose = Pose()
    private val defaultLook = LookTarget(0f, 0.04f)

    private var rngState: Long = seed or 1L
    private var nextBlink = 1.5
    private var blinkStart: Double? = null
    private var nextGlance = 3.8
    private var glanceEnd = 0.0
    private var glanceTarget: LookTarget? = null
    private var nextSaccade = 1.2
    private var saccadeYaw = 0f
    private var saccadePitch = 0f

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

        if (emotion != Emotion.NEUTRAL && tSec > emotionUntilSec) {
            emotion = Emotion.NEUTRAL
        }

        when (emotion) {
            Emotion.HAPPY -> { raw.browLift = 0.012f; raw.browTilt = 0.14f; raw.smile = 0.78f }
            Emotion.CURIOUS -> { raw.browLift = 0.019f; raw.browTilt = 0.30f; raw.smile = 0.16f; raw.headRoll += 0.11f }
            Emotion.EXCITED -> { raw.browLift = 0.026f; raw.browTilt = 0.18f; raw.smile = 1.0f; raw.eyesOpen = 1.15f }
            Emotion.CALM -> { raw.browLift = -0.005f; raw.browTilt = -0.08f; raw.smile = 0.32f; raw.eyesOpen = 0.86f }
            Emotion.SURPRISED -> { raw.browLift = 0.032f; raw.browTilt = 0.0f; raw.smile = 0.0f; raw.eyesOpen = 1.28f }
            Emotion.NEUTRAL -> { raw.browLift = 0f; raw.browTilt = 0f; raw.smile = 0.22f }
        }

        // Inharmonic multi-frequency idle oscillators (eliminates metronomic loop feel)
        val breathPrimary = sin((tSec * twoPi / 4.1).toFloat())
        val breathSettle = sin((tSec * twoPi / 6.7 + 0.9).toFloat())
        val breath = breathPrimary * 0.74f + breathSettle * 0.26f
        val weightShift = sin((tSec * twoPi / 8.9).toFloat()) * 0.72f + sin((tSec * twoPi / 13.4 + 1.3).toFloat()) * 0.28f
        val armPhaseLag = sin((tSec * twoPi / 8.9 - 0.42).toFloat())
        val microDrift = sin((tSec * twoPi / 5.7 + 0.4).toFloat())

        if (isRobot) {
            // Distinct cute playful robot bobble mode
            raw.squash = breathPrimary * 0.022f
            raw.bob = abs(sin((tSec * twoPi / 2.1).toFloat())) * 0.011f
            raw.roll = sin((tSec * twoPi / 5.8).toFloat()) * 0.048f
            raw.pelvisTilt = sin((tSec * twoPi / 5.8).toFloat()) * 0.024f
            raw.twist = sin((tSec * twoPi / 5.2).toFloat()) * 0.045f
            raw.armPlus = 0.12f + breathPrimary * 0.045f
            raw.armMinus = 0.12f + breathPrimary * 0.045f
            raw.elbowPlus = 0.10f
            raw.elbowMinus = 0.10f
            raw.swingPlus = sin((tSec * twoPi / 5.8).toFloat()) * 0.08f
            raw.swingMinus = -sin((tSec * twoPi / 5.8).toFloat()) * 0.08f
        } else {
            // Organic contrapposto idle: weight shifts onto planted leg, torso counter-balances,
            // pelvis counter-rotates subtly, head stays poised, elbows trail shoulder arcs.
            val absShift = abs(weightShift)
            raw.squash = breath * 0.0085f
            // Gentle dip during weight transfer + soft inhale lift
            raw.bob = breath * 0.0032f - (1f - absShift) * 0.0022f
            raw.hipShift = weightShift * 0.012f
            raw.pelvisTilt = -weightShift * 0.036f
            raw.pelvisYaw = weightShift * 0.048f
            // Upper spine counter-balances pelvis so shoulders & head look poised
            raw.roll = weightShift * 0.026f
            raw.twist = -weightShift * 0.034f + microDrift * 0.014f
            raw.lean = 0.018f + breath * 0.012f

            // Natural relaxed arms with phase-lagged elbow follow-through
            raw.armPlus = 0.075f + breath * 0.018f + max(0f, -weightShift) * 0.024f
            raw.armMinus = 0.075f + breath * 0.018f + max(0f, weightShift) * 0.024f
            raw.swingPlus = weightShift * 0.036f + microDrift * 0.018f
            raw.swingMinus = -weightShift * 0.036f - microDrift * 0.016f
            raw.elbowPlus = 0.28f + armPhaseLag * 0.065f + breath * 0.025f
            raw.elbowMinus = 0.28f - armPhaseLag * 0.065f + breath * 0.025f

            // Weight-bearing vs. relaxed unloaded leg & knee bend
            val unloadRight = max(0f, weightShift)
            val unloadLeft = max(0f, -weightShift)
            raw.kneePlus = 0.04f + unloadRight * 0.14f
            raw.kneeMinus = 0.04f + unloadLeft * 0.14f
            raw.legPlus = -raw.kneePlus * 0.52f
            raw.legMinus = raw.kneeMinus * 0.52f

            // Subtle breathing head lift & counter-roll so eyes stay level
            raw.headPitch -= breath * 0.016f
            raw.headRoll -= weightShift * 0.014f
        }

        // Natural blinking with occasional quick double-blink
        if (blinkStart == null && tSec >= nextBlink) blinkStart = tSec
        blinkStart?.let { bs ->
            val bt = (tSec - bs).toFloat()
            if (bt < 0.15f) {
                val u = abs(bt - 0.072f) / 0.075f
                raw.eyesOpen = min(raw.eyesOpen, smoothStep(u).coerceAtLeast(0.05f))
            } else {
                blinkStart = null
                nextBlink = if (rand01() < 0.16f) tSec + 0.24 else tSec + 2.4 + rand01() * 3.8
            }
        }

        // Subtle head micro-saccades for lifelike alertness (Natural mode)
        if (!isRobot && tSec >= nextSaccade) {
            saccadeYaw = (-0.045f + rand01() * 0.09f)
            saccadePitch = (-0.03f + rand01() * 0.06f)
            nextSaccade = tSec + 1.1 + rand01() * 2.2
        }

        // Idle curious glances when viewer is not tracked
        if (look == null) {
            if (glanceTarget != null && tSec > glanceEnd) glanceTarget = null
            else if (glanceTarget == null && tSec >= nextGlance) {
                glanceTarget = LookTarget(-0.62f + rand01() * 1.24f, -0.10f + rand01() * 0.38f)
                glanceEnd = tSec + 1.4 + rand01() * 1.6
                nextGlance = glanceEnd + 3.0 + rand01() * 3.8
            }
        } else glanceTarget = null

        val target = look ?: glanceTarget ?: defaultLook
        if (abs(target.yaw - facing) > 0.58f) desiredFacing = target.yaw * 0.78f
        else if (look == null && abs(facing) > 0.05f && glanceTarget == null) desiredFacing = 0f
        facing = facingSpring.step(desiredFacing, dt)

        val relYaw = (target.yaw - facing + if (isRobot) 0f else saccadeYaw).coerceIn(-MAX_YAW, MAX_YAW)
        val relPitch = (target.pitch + if (isRobot) 0f else saccadePitch).coerceIn(-MAX_PITCH * 0.6f, MAX_PITCH)
        raw.headYaw += relYaw
        raw.headPitch += relPitch
        if (!isRobot) {
            // Natural neck -> upper spine -> subtle pelvis chain when turning to look
            raw.twist += relYaw * 0.19f
            raw.pelvisYaw += relYaw * 0.07f
            raw.headRoll += relYaw * 0.06f
        }
        if (target.pitch > MAX_PITCH) raw.lean -= min(0.45f, (target.pitch - MAX_PITCH) * 0.70f)

        // Dance
        val danceTarget = if (beat == null || danceStyle == DanceStyle.NONE || activeAct != null) 0f else 1f
        val dAmt = danceAmount.step(danceTarget, dt)
        if (dAmt > 0.01f && beat != null) applyDance(raw, danceStyle, beat, dAmt, isRobot)

        // Audio-reactive talk pulse + organic conversational hand gestures
        if (talkAmplitude > 0.02f) {
            val pulse = talkAmplitude.coerceIn(0f, 1f)
            val gestureSide = sin((tSec * 2.8).toFloat())
            raw.talkOpen = pulse
            raw.squash += pulse * 0.028f
            raw.headPitch -= pulse * 0.075f
            raw.headRoll += gestureSide * pulse * 0.055f
            raw.bob += pulse * 0.008f
            raw.browLift += pulse * 0.015f
            raw.smile = max(raw.smile, 0.48f + pulse * 0.34f)
            if (activeAct == null) {
                raw.armPlus += pulse * (0.26f + 0.12f * max(0f, gestureSide))
                raw.armMinus += pulse * (0.22f + 0.12f * max(0f, -gestureSide))
                raw.elbowPlus += pulse * 0.52f
                raw.elbowMinus += pulse * 0.44f
                raw.swingPlus -= pulse * 0.24f
                raw.swingMinus -= pulse * 0.20f
            }
        }

        // Active gesture with anticipation, expressive arc, and smooth settle
        activeAct?.let { act ->
            val elapsed = (tSec - actStartSec).toFloat()
            if (elapsed >= act.durationSec) {
                activeAct = null
            } else {
                val u = (elapsed / act.durationSec).coerceIn(0f, 1f)
                val inOut = smoothStep(min(u * 5.2f, (1f - u) * 4.8f))
                when (act) {
                    Act.WAVE -> {
                        val waveOsc = sin(elapsed * twoPi * 2.35f)
                        raw.armPlus = 2.38f * inOut
                        raw.elbowPlus = (0.72f + waveOsc * 0.22f) * inOut
                        raw.swingPlus = waveOsc * 0.32f * inOut
                        raw.armMinus = 0.16f * inOut
                        raw.elbowMinus = 0.36f * inOut
                        raw.hipShift += 0.014f * inOut
                        raw.pelvisTilt -= 0.03f * inOut
                        raw.twist += 0.12f * inOut
                        raw.headRoll += (0.15f + waveOsc * 0.03f) * inOut
                        if (u < 0.22f) {
                            val hopU = sin((u / 0.22f) * PI.toFloat())
                            raw.hop += hopU * 0.048f
                            raw.kneePlus += hopU * 0.22f
                            raw.kneeMinus += hopU * 0.22f
                        }
                        raw.eyesOpen = max(raw.eyesOpen, 0.92f - 0.30f * inOut)
                        raw.browLift = 0.017f * inOut; raw.smile = 0.88f * inOut
                    }
                    Act.GIGGLE -> {
                        val giggleWave = sin(u * PI.toFloat() * 5f) * (1f - u)
                        raw.squash += giggleWave * 0.09f
                        raw.hop += sin(u * PI.toFloat()) * 0.072f
                        raw.headRoll += sin(u * PI.toFloat() * 4f) * 0.15f * (1f - u)
                        raw.twist += giggleWave * 0.10f
                        raw.eyesOpen = 0.32f
                        raw.armPlus += 0.58f * inOut; raw.armMinus += 0.58f * inOut
                        raw.elbowPlus += 0.82f * inOut; raw.elbowMinus += 0.82f * inOut
                        raw.kneePlus += 0.20f * inOut; raw.kneeMinus += 0.20f * inOut
                        raw.browLift = 0.022f; raw.smile = 1.0f
                    }
                    Act.APPEAR -> {
                        raw.squash -= sin(u * PI.toFloat()) * 0.12f
                        val lift = 1.62f * sin(u * PI.toFloat())
                        raw.armPlus += lift; raw.armMinus += lift
                        raw.elbowPlus += 0.48f * inOut; raw.elbowMinus += 0.48f * inOut
                        raw.kneePlus += (1f - u) * 0.22f; raw.kneeMinus += (1f - u) * 0.22f
                        raw.browLift = 0.024f * inOut; raw.smile = 0.82f * inOut
                    }
                    Act.CHEER -> {
                        raw.armPlus = 2.55f * inOut; raw.armMinus = 2.55f * inOut
                        raw.elbowPlus = 0.34f * inOut; raw.elbowMinus = 0.34f * inOut
                        val bounce = abs(sin(u * PI.toFloat() * 3f))
                        raw.hop += bounce * 0.056f
                        raw.kneePlus += (1f - bounce) * 0.28f * inOut
                        raw.kneeMinus += (1f - bounce) * 0.28f * inOut
                        raw.headPitch -= 0.20f * inOut
                        raw.pelvisYaw += sin(u * twoPi * 1.5f) * 0.08f * inOut
                        raw.browLift = 0.026f * inOut; raw.smile = 1.0f * inOut
                    }
                    Act.OFFER -> {
                        raw.swingPlus = -1.28f * inOut; raw.swingMinus = -1.28f * inOut
                        raw.armPlus = 0.26f * inOut; raw.armMinus = 0.26f * inOut
                        raw.elbowPlus = 0.70f * inOut; raw.elbowMinus = 0.70f * inOut
                        raw.headPitch -= 0.28f * inOut; raw.lean += 0.10f * inOut
                        raw.browLift = 0.015f * inOut; raw.smile = 0.74f * inOut
                    }
                    Act.LISTEN -> {
                        val enter = smoothStep(min(1f, elapsed * 3.6f))
                        val mic = listenAmplitude.coerceIn(0f, 1f)
                        raw.floatY += (0.016f + sin(elapsed * 3.0f) * 0.005f + mic * 0.013f) * enter
                        raw.lean = (0.22f + mic * 0.07f) * enter
                        raw.armPlus = (1.88f + mic * 0.15f) * enter
                        raw.elbowPlus = (1.00f + mic * 0.12f) * enter
                        raw.swingPlus = (-0.48f + sin(elapsed * 3.8f) * 0.06f) * enter
                        raw.armMinus = (0.34f + mic * 0.16f) * enter
                        raw.elbowMinus = (0.42f + mic * 0.14f) * enter
                        raw.swingMinus = 0.16f * enter
                        raw.headRoll = (0.20f + sin(elapsed * 2.0f) * 0.04f - mic * 0.07f) * enter
                        raw.headPitch = (-0.07f + sin(elapsed * 7.2f) * 0.06f * mic + mic * 0.12f) * enter
                        raw.twist = (-0.14f) * enter
                        raw.eyesOpen = 1.18f + mic * 0.16f
                        raw.browLift = (0.022f + mic * 0.012f) * enter
                        raw.browTilt = 0.24f * enter
                        raw.squash += mic * 0.042f
                        raw.bob += mic * 0.012f
                        raw.talkOpen = 0.10f + mic * 0.42f
                    }
                    Act.THINK -> {
                        val enter = smoothStep(min(1f, elapsed * 3.0f))
                        raw.floatY += (0.022f + sin(elapsed * 2.4f) * 0.007f) * enter
                        raw.headYaw = (0.26f + sin(elapsed * 1.3f) * 0.13f) * enter
                        raw.headPitch = (-0.16f + cos(elapsed * 1.7f) * 0.06f) * enter
                        raw.headRoll = (-0.14f) * enter
                        raw.roll += sin(elapsed * 2.0f) * 0.036f * enter
                        raw.armPlus = 1.42f * enter
                        raw.elbowPlus = 1.18f * enter
                        raw.swingPlus = -0.80f * enter
                        raw.armMinus = 0.28f * enter
                        raw.elbowMinus = 0.45f * enter
                        raw.eyesOpen = 0.72f
                        raw.browLift = 0.010f * enter
                        raw.browTilt = -0.22f * enter
                    }
                    Act.NAP -> {
                        raw.eyesOpen = 0.06f
                        raw.headPitch = 0.30f * inOut
                        raw.lean = 0.11f * inOut
                        raw.squash = breathPrimary * 0.020f
                        raw.kneePlus = 0.14f * inOut; raw.kneeMinus = 0.14f * inOut
                        raw.elbowPlus = 0.45f * inOut; raw.elbowMinus = 0.45f * inOut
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
        outPose.pelvisYaw = pelvisYawSpring.step(raw.pelvisYaw, dt)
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
        val rollScale = if (isRobot) 1.0f else 0.42f
        p.smile = max(p.smile, 0.72f * a)
        p.browLift += 0.012f * pulse * a

        when (style) {
            DanceStyle.BOUNCE -> {
                p.hop += 0.042f * pulse * a
                p.squash += ((1f - pulse) * 0.042f - 0.014f) * a
                p.kneePlus += (1f - pulse) * 0.30f * a
                p.kneeMinus += (1f - pulse) * 0.30f * a
                p.hipShift += 0.016f * side * pulse * a
                p.pelvisYaw += 0.14f * side * pulse * a
                p.twist -= 0.10f * side * pulse * a
                p.armPlus += (if (side > 0) 1.75f else 0.42f) * pulse * a
                p.armMinus += (if (side < 0) 1.75f else 0.42f) * pulse * a
                p.elbowPlus += (0.50f + 0.34f * pulse) * a
                p.elbowMinus += (0.50f + 0.34f * pulse) * a
                p.headRoll += 0.08f * side * rollScale * a
                p.headPitch += 0.06f * pulse * a
            }
            DanceStyle.SWAY -> {
                val s = sin(bar2 * twoPi)
                val sLag = sin(bar2 * twoPi - 0.45f)
                p.hipShift += 0.022f * s * a
                p.pelvisTilt -= 0.08f * s * a
                p.pelvisYaw += 0.16f * s * a
                p.roll += 0.10f * s * rollScale * a
                p.twist -= 0.14f * s * a
                p.armPlus += (0.85f + 0.42f * sLag) * a
                p.armMinus += (0.85f - 0.42f * sLag) * a
                p.elbowPlus += (0.52f + 0.28f * sLag) * a
                p.elbowMinus += (0.52f - 0.28f * sLag) * a
                p.legPlus += max(0f, s) * 0.28f * a
                p.kneePlus += max(0f, s) * 0.38f * a
                p.legMinus += max(0f, -s) * 0.28f * a
                p.kneeMinus += max(0f, -s) * 0.38f * a
                p.bob += 0.010f * pulse * a
                p.headRoll -= 0.06f * s * rollScale * a
            }
            DanceStyle.SPIN -> {
                p.hop += 0.028f * pulse * a
                p.armPlus += 1.32f * a; p.armMinus += 1.32f * a
                p.elbowPlus += 0.42f * a; p.elbowMinus += 0.42f * a
                p.swingPlus -= 0.36f * a; p.swingMinus -= 0.36f * a
                p.kneePlus += (1f - pulse) * 0.18f * a
                p.kneeMinus += (1f - pulse) * 0.18f * a
                val cycle = beat % 8f
                if (cycle >= 6f) {
                    val u = (cycle - 6f) / 2f
                    val e = u * u * (3f - 2f * u)
                    p.spin += e * twoPi * a
                    p.armPlus += sin(u * PI.toFloat()) * a; p.armMinus += sin(u * PI.toFloat()) * a
                } else {
                    p.roll += 0.055f * side * rollScale * a
                    p.pelvisYaw += 0.10f * side * a
                }
            }
            DanceStyle.ROBOT -> {
                val snap = smoothStep(min(1f, ph * 5.2f)) * a
                when (beat.toInt() % 4) {
                    0 -> { p.armPlus += 1.55f * snap; p.elbowPlus += 0.95f * snap; p.armMinus += 0.25f * snap; p.headRoll += 0.24f * snap }
                    1 -> { p.armPlus += 0.25f * snap; p.armMinus += 1.55f * snap; p.elbowMinus += 0.95f * snap; p.headRoll -= 0.24f * snap }
                    2 -> { p.armPlus += 1.55f * snap; p.armMinus += 1.55f * snap; p.elbowPlus += 0.70f * snap; p.elbowMinus += 0.70f * snap }
                    else -> { p.armPlus += 0.65f * snap; p.armMinus += 0.65f * snap; p.headRoll += 0.18f * snap }
                }
                p.twist += 0.65f * p.headRoll; p.bob += 0.018f * pulse * a
            }
            DanceStyle.FLOAT -> {
                val floatOsc = sin(beat * PI.toFloat() * 0.5f)
                p.floatY += (floatOsc * 0.048f + 0.052f) * a + 0.030f * a
                p.armPlus += (1.08f + sin(ph * twoPi) * 0.40f) * a
                p.armMinus += (1.08f + sin(ph * twoPi) * 0.40f) * a
                p.elbowPlus += 0.38f * a; p.elbowMinus += 0.38f * a
                p.kneePlus += 0.24f * a; p.kneeMinus += 0.18f * a
                p.pelvisYaw += floatOsc * 0.10f * a
                p.roll += floatOsc * 0.08f * rollScale * a
            }
            DanceStyle.NONE -> Unit
        }
    }
}
