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

/**
 * Contextual social & spatial awareness for Joint Attention, Proxemics, and Duet Turn-Taking.
 */
data class SocialContext(
    val hasPartner: Boolean = false,
    val partnerDirectionX: Float = 0f,     // +1f if partner stands to the right, -1f if to the left
    val partnerSpeaking: Float = 0f,       // 0..1 speaking amplitude of the other companion
    val partnerEmotion: Emotion = Emotion.NEUTRAL,
    val partnerActing: Boolean = false,
    val viewerPresent: Boolean = false,    // true when camera/eye tracker actively sees the user
    val viewerDistanceM: Float = 0.46f,    // viewer distance in meters for proxemic scaling
    val isSecondaryCompanion: Boolean = false
)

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
    var eyeLeftOpen: Float = 1f,
    var eyeRightOpen: Float = 1f,
    var eyeGazeX: Float = 0f,
    var eyeGazeY: Float = 0f,
    var talkOpen: Float = 0f,
    var browLift: Float = 0f,
    var browTilt: Float = 0f,
    var browLeftLift: Float = 0f,
    var browRightLift: Float = 0f,
    var browLeftTilt: Float = 0f,
    var browRightTilt: Float = 0f,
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
        eyesOpen = 1f; eyeLeftOpen = 1f; eyeRightOpen = 1f
        eyeGazeX = 0f; eyeGazeY = 0f
        talkOpen = 0f
        browLift = 0f; browTilt = 0f
        browLeftLift = 0f; browRightLift = 0f
        browLeftTilt = 0f; browRightTilt = 0f
        smile = 0f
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
 * v9.1 Social Presence & Biological Cadence Brain:
 * - Non-looping stochastic posture holds & weight shifts (humans hold a stance, then shift—never metronomic loops)
 * - Periodic deep biological sighs, eye-leads-head saccades, and asymmetric facial micro-expressions
 * - Triadic Joint Attention, Proxemics, and Interactional Synchrony when two companions share the stage:
 *   companions trade social glances, backchannel-nod when the other speaks, glance back at the user's camera,
 *   and adopt complementary (never cloned or mirrored) posture and rhythm.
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

    // Fast ocular saccade springs (eyes lead the head)
    private val eyeGazeXSpring = Spring1(0f, 30f)
    private val eyeGazeYSpring = Spring1(0f, 30f)
    private val stanceSpring = Spring1(0f, 2.2f)

    // Full-body + granular joint + asymmetric facial expression springs
    private val hopSpring = Spring1(0f, 17f)
    private val floatSpring = Spring1(0f, 7.5f)
    private val bobSpring = Spring1(0f, 13f)
    private val squashSpring = Spring1(0f, 15f)
    private val hipShiftSpring = Spring1(0f, 7.5f)
    private val pelvisTiltSpring = Spring1(0f, 8.5f)
    private val pelvisYawSpring = Spring1(0f, 8.5f)
    private val leanSpring = Spring1(0f, 9.5f)
    private val twistSpring = Spring1(0f, 9.5f)
    private val rollSpring = Spring1(0f, 10f)
    private val armPlusSpring = Spring1(0f, 12f)
    private val armMinusSpring = Spring1(0f, 12f)
    private val elbowPlusSpring = Spring1(0f, 11f)
    private val elbowMinusSpring = Spring1(0f, 11f)
    private val swingPlusSpring = Spring1(0f, 12f)
    private val swingMinusSpring = Spring1(0f, 12f)
    private val legPlusSpring = Spring1(0f, 12.5f)
    private val legMinusSpring = Spring1(0f, 12.5f)
    private val kneePlusSpring = Spring1(0f, 14f)
    private val kneeMinusSpring = Spring1(0f, 14f)
    private val eyeLeftSpring = Spring1(1f, 26f)
    private val eyeRightSpring = Spring1(1f, 26f)
    private val talkSpring = Spring1(0f, 22f)
    private val browLeftLiftSpring = Spring1(0f, 15f)
    private val browRightLiftSpring = Spring1(0f, 15f)
    private val browLeftTiltSpring = Spring1(0f, 15f)
    private val browRightTiltSpring = Spring1(0f, 15f)
    private val smileSpring = Spring1(0f, 13f)

    private val rawPose = Pose()
    private val outPose = Pose()
    private val defaultLook = LookTarget(0f, 0.04f)

    private var rngState: Long = (seed * 6364136223846793005L + 1442695040888963407L) or 1L

    // Individual biological personality traits (so no two companions ever sync or loop identically)
    private val breathPeriod: Float = 3.7f + rand01() * 1.1f
    private val phaseOffset: Float = rand01() * 6.283185f
    private val quirkSide: Float = if (rand01() > 0.5f) 1f else -1f

    // Stochastic biological cadence timers
    private var nextBlink = 1.4 + rand01() * 1.5
    private var blinkStart: Double? = null
    private var nextSigh = 9.0 + rand01() * 10.0
    private var sighStart: Double? = null

    private var stanceTarget: Float = (rand01() - 0.5f) * 1.2f
    private var nextStanceShift = 2.8 + rand01() * 3.5

    private var nextGlance = 3.8 + rand01() * 2.5
    private var glanceEnd = 0.0
    private var glanceTarget: LookTarget? = null

    // Social gaze & conversational backchanneling state
    private var nextSocialGlance = 4.2 + rand01() * 4.0
    private var socialGlanceEnd = 0.0
    private var nextBackchannelNod = 1.2 + rand01() * 1.5
    private var nodStart: Double? = null
    private var nextMicroExpression = 4.5 + rand01() * 5.0
    private var microExprEnd = 0.0
    private var microExprKind = 0 // 0=none, 1=curious single brow, 2=warm soft squint, 3=thoughtful tilt

    private var nextSaccade = 0.9 + rand01() * 1.2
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

    fun resetOrientation() {
        facing = 0f
        desiredFacing = 0f
        glanceTarget = null
        socialGlanceEnd = 0.0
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
        listenAmplitude: Float = 0f,
        social: SocialContext = SocialContext()
    ): Pose {
        val raw = rawPose
        raw.reset()
        val twoPi = 2f * PI.toFloat()
        val isRobot = motionStyle == MotionStyle.ROBOT

        if (emotion != Emotion.NEUTRAL && tSec > emotionUntilSec) {
            emotion = Emotion.NEUTRAL
        }

        // Base emotional expression (with natural facial asymmetry rather than stamped symmetry)
        when (emotion) {
            Emotion.HAPPY -> {
                raw.browLeftLift = 0.012f; raw.browRightLift = 0.014f
                raw.browLeftTilt = 0.14f; raw.browRightTilt = 0.16f
                raw.smile = 0.80f
                // Duchenne smile slightly narrows lower lids warmly
                raw.eyeLeftOpen = 0.90f; raw.eyeRightOpen = 0.90f
            }
            Emotion.CURIOUS -> {
                // Classic asymmetric single-eyebrow intrigue
                val hi = 0.024f; val lo = 0.008f
                raw.browLeftLift = if (quirkSide > 0f) hi else lo
                raw.browRightLift = if (quirkSide > 0f) lo else hi
                raw.browLeftTilt = if (quirkSide > 0f) 0.34f else 0.12f
                raw.browRightTilt = if (quirkSide > 0f) 0.12f else 0.34f
                raw.smile = 0.18f
                raw.headRoll += 0.12f * quirkSide
            }
            Emotion.EXCITED -> {
                raw.browLeftLift = 0.026f; raw.browRightLift = 0.028f
                raw.browLeftTilt = 0.18f; raw.browRightTilt = 0.20f
                raw.smile = 1.0f
                raw.eyeLeftOpen = 1.16f; raw.eyeRightOpen = 1.16f
            }
            Emotion.CALM -> {
                raw.browLeftLift = -0.005f; raw.browRightLift = -0.005f
                raw.browLeftTilt = -0.08f; raw.browRightTilt = -0.08f
                raw.smile = 0.34f
                raw.eyeLeftOpen = 0.84f; raw.eyeRightOpen = 0.84f
            }
            Emotion.SURPRISED -> {
                raw.browLeftLift = 0.034f; raw.browRightLift = 0.034f
                raw.browLeftTilt = 0.02f; raw.browRightTilt = 0.02f
                raw.smile = 0.0f
                raw.eyeLeftOpen = 1.28f; raw.eyeRightOpen = 1.28f
            }
            Emotion.NEUTRAL -> {
                raw.smile = 0.22f
            }
        }

        // Non-looping organic breathing (personalized period + occasional deep biological sigh)
        val tLocal = tSec.toFloat() + phaseOffset
        val breathPrimary = sin(tLocal * twoPi / breathPeriod)
        val breathHarmonic = sin(tLocal * twoPi / (breathPeriod * 1.618f) + 1.1f)
        var breath = breathPrimary * 0.72f + breathHarmonic * 0.28f

        if (!isRobot && sighStart == null && tSec >= nextSigh && activeAct == null) {
            sighStart = tSec
        }
        var sighLift = 0f
        sighStart?.let { ss ->
            val st = (tSec - ss).toFloat()
            if (st < 2.1f) {
                // Smooth inhale peak at 0.75s, relaxed exhale settle to 2.1s
                sighLift = if (st < 0.75f) smoothStep(st / 0.75f) else 1f - smoothStep((st - 0.75f) / 1.35f)
                breath += sighLift * 0.65f
            } else {
                sighStart = null
                nextSigh = tSec + 11.0 + rand01() * 11.0
            }
        }

        // Stochastic posture-hold state machine (humans settle onto one hip, hold 3–7s, then shift)
        if (!isRobot && tSec >= nextStanceShift && activeAct == null) {
            val rollPick = rand01()
            val bias = if (social.hasPartner) -social.partnerDirectionX * 0.35f else 0f
            stanceTarget = when {
                rollPick < 0.36f -> (-0.85f + bias).coerceIn(-1f, 1f)
                rollPick < 0.72f -> (0.85f + bias).coerceIn(-1f, 1f)
                else -> (bias * 0.5f)
            }
            nextStanceShift = tSec + 3.4 + rand01() * 4.6
        }
        val weightShift = stanceSpring.step(if (isRobot) 0f else stanceTarget, dt)
        val microDrift = sin(tLocal * twoPi / 5.9f) * 0.65f + sin(tLocal * twoPi / 9.3f + 0.7f) * 0.35f
        val armLag = sin(tLocal * twoPi / (breathPeriod * 1.35f) - 0.45f)

        // Proxemics factor: viewer closer -> warmer subtle lean; farther -> more open posture
        val proxemicClose = if (social.viewerPresent) ((0.50f - social.viewerDistanceM) / 0.24f).coerceIn(0f, 1f) else 0f

        if (isRobot) {
            raw.squash = breathPrimary * 0.022f
            raw.bob = abs(sin(tLocal * twoPi / 2.1f)) * 0.011f
            raw.roll = sin(tLocal * twoPi / 5.8f) * 0.048f
            raw.pelvisTilt = sin(tLocal * twoPi / 5.8f) * 0.024f
            raw.twist = sin(tLocal * twoPi / 5.2f) * 0.045f
            raw.armPlus = 0.12f + breathPrimary * 0.045f
            raw.armMinus = 0.12f + breathPrimary * 0.045f
            raw.elbowPlus = 0.10f
            raw.elbowMinus = 0.10f
            raw.swingPlus = sin(tLocal * twoPi / 5.8f) * 0.08f
            raw.swingMinus = -sin(tLocal * twoPi / 5.8f) * 0.08f
        } else {
            val absShift = abs(weightShift)
            raw.squash = breath * 0.0085f
            raw.bob = breath * 0.0034f + sighLift * 0.0045f - (1f - absShift) * 0.0018f
            raw.hipShift = weightShift * 0.013f
            raw.pelvisTilt = -weightShift * 0.038f
            raw.pelvisYaw = weightShift * 0.052f
            // Upper spine counter-balances pelvis so shoulders & head stay naturally poised
            raw.roll = weightShift * 0.028f + microDrift * 0.010f
            raw.twist = -weightShift * 0.036f + microDrift * 0.016f
            raw.lean = 0.016f + breath * 0.013f + proxemicClose * 0.045f

            // Natural relaxed asymmetric arms with subtle elbow follow-through
            val restBias = if (social.isSecondaryCompanion) 0.045f else 0f
            raw.armPlus = 0.072f + breath * 0.018f + sighLift * 0.035f + max(0f, -weightShift) * 0.028f + restBias
            raw.armMinus = 0.072f + breath * 0.018f + sighLift * 0.035f + max(0f, weightShift) * 0.028f
            raw.swingPlus = weightShift * 0.042f + microDrift * 0.020f
            raw.swingMinus = -weightShift * 0.032f - microDrift * 0.018f
            raw.elbowPlus = 0.27f + armLag * 0.055f + breath * 0.025f + (if (social.isSecondaryCompanion) 0.14f else 0f)
            raw.elbowMinus = 0.25f - armLag * 0.050f + breath * 0.025f

            val unloadRight = max(0f, weightShift)
            val unloadLeft = max(0f, -weightShift)
            raw.kneePlus = 0.04f + unloadRight * 0.14f
            raw.kneeMinus = 0.04f + unloadLeft * 0.14f
            raw.legPlus = -raw.kneePlus * 0.52f
            raw.legMinus = raw.kneeMinus * 0.52f

            raw.headPitch -= breath * 0.016f + sighLift * 0.025f
            raw.headRoll -= weightShift * 0.015f
        }

        // Spontaneous subtle micro-expressions (breaks deadpan idle feel)
        if (!isRobot && emotion == Emotion.NEUTRAL && activeAct == null) {
            if (tSec >= nextMicroExpression) {
                microExprKind = 1 + (rand01() * 3f).toInt().coerceIn(0, 2)
                microExprEnd = tSec + 1.6 + rand01() * 1.8
                nextMicroExpression = microExprEnd + 4.5 + rand01() * 6.5
            }
            if (tSec < microExprEnd) {
                when (microExprKind) {
                    1 -> { // Subtle curious single-brow quirk
                        if (quirkSide > 0f) { raw.browLeftLift += 0.011f; raw.browLeftTilt += 0.16f }
                        else { raw.browRightLift += 0.011f; raw.browRightTilt += 0.16f }
                        raw.headRoll += 0.05f * quirkSide
                    }
                    2 -> { // Warm soft smile + gentle eye squint
                        raw.smile = max(raw.smile, 0.44f)
                        raw.eyeLeftOpen = min(raw.eyeLeftOpen, 0.88f)
                        raw.eyeRightOpen = min(raw.eyeRightOpen, 0.88f)
                    }
                    3 -> { // Slight thoughtful head tilt
                        raw.headRoll -= 0.065f * quirkSide
                        raw.headPitch -= 0.03f
                    }
                }
            }
        }

        // Natural blinking with occasional quick double-blink
        if (blinkStart == null && tSec >= nextBlink) blinkStart = tSec
        blinkStart?.let { bs ->
            val bt = (tSec - bs).toFloat()
            if (bt < 0.15f) {
                val u = abs(bt - 0.072f) / 0.075f
                val lid = smoothStep(u).coerceAtLeast(0.05f)
                raw.eyeLeftOpen = min(raw.eyeLeftOpen, lid)
                raw.eyeRightOpen = min(raw.eyeRightOpen, lid)
            } else {
                blinkStart = null
                nextBlink = if (rand01() < 0.16f) tSec + 0.24 else tSec + 2.3 + rand01() * 3.9
            }
        }

        // Ocular micro-saccades (rapid eye darts)
        if (!isRobot && tSec >= nextSaccade) {
            saccadeYaw = (-0.055f + rand01() * 0.11f)
            saccadePitch = (-0.035f + rand01() * 0.07f)
            nextSaccade = tSec + 0.9 + rand01() * 2.1
        }

        // --- TRIADIC JOINT ATTENTION & SOCIAL GAZE (User Camera <-> Companion <-> Partner) ---
        val partnerLookYaw = (social.partnerDirectionX * 0.62f).coerceIn(-MAX_YAW, MAX_YAW)
        var socialLookOverride: LookTarget? = null

        if (social.hasPartner && activeAct == null) {
            val partnerTalkingNow = social.partnerSpeaking > 0.08f
            val partnerBusy = partnerTalkingNow || social.partnerActing

            if (partnerBusy) {
                // Conversational turn-taking: watch the speaking/acting partner, with periodic triadic glances at the user
                val checkUserWindow = sin((tSec * 0.85 + phaseOffset).toFloat()) > 0.62f
                socialLookOverride = if (checkUserWindow && look != null) {
                    look
                } else {
                    LookTarget(partnerLookYaw, 0.02f)
                }
                // Attentive listening posture & empathetic smile/brow
                raw.lean += 0.055f
                raw.headRoll += -social.partnerDirectionX * 0.09f
                raw.browLeftLift += 0.008f; raw.browRightLift += 0.012f
                raw.smile = max(raw.smile, 0.42f)

                // Conversational backchanneling nods while the other AI speaks
                if (partnerTalkingNow && nodStart == null && tSec >= nextBackchannelNod) {
                    nodStart = tSec
                }
                nodStart?.let { ns ->
                    val nt = (tSec - ns).toFloat()
                    if (nt < 0.52f) {
                        val nod = sin((nt / 0.52f) * PI.toFloat() * 2f) * 0.13f
                        raw.headPitch += nod
                    } else {
                        nodStart = null
                        nextBackchannelNod = tSec + 1.5 + rand01() * 1.9
                    }
                }
            } else {
                // Spontaneous staggered social glances between companions when idle
                if (tSec >= nextSocialGlance) {
                    socialGlanceEnd = tSec + 1.2 + rand01() * 1.4
                    nextSocialGlance = socialGlanceEnd + 4.8 + rand01() * 6.5
                }
                if (tSec < socialGlanceEnd) {
                    socialLookOverride = LookTarget(partnerLookYaw, 0.03f)
                    raw.smile = max(raw.smile, 0.36f)
                    raw.headRoll += -social.partnerDirectionX * 0.05f
                } else if (social.partnerEmotion != Emotion.NEUTRAL && emotion == Emotion.NEUTRAL) {
                    // Subtle empathetic contagion (mirror warmth without copying exact pose)
                    raw.smile = max(raw.smile, 0.40f)
                }
            }
        }

        // Idle curious glances when viewer is not tracked and no social gaze is active
        if (look == null && socialLookOverride == null) {
            if (glanceTarget != null && tSec > glanceEnd) glanceTarget = null
            else if (glanceTarget == null && tSec >= nextGlance) {
                glanceTarget = LookTarget(-0.62f + rand01() * 1.24f, -0.10f + rand01() * 0.38f)
                glanceEnd = tSec + 1.4 + rand01() * 1.6
                nextGlance = glanceEnd + 3.0 + rand01() * 3.8
            }
        } else {
            glanceTarget = null
        }

        val target = socialLookOverride ?: look ?: glanceTarget ?: defaultLook
        if (abs(target.yaw - facing) > 0.54f) desiredFacing = target.yaw * 0.72f
        else if (look == null && socialLookOverride == null && abs(facing) > 0.05f && glanceTarget == null) desiredFacing = 0f
        facing = facingSpring.step(desiredFacing, dt)

        val relYaw = (target.yaw - facing + if (isRobot) 0f else saccadeYaw).coerceIn(-MAX_YAW, MAX_YAW)
        val relPitch = (target.pitch + if (isRobot) 0f else saccadePitch).coerceIn(-MAX_PITCH * 0.6f, MAX_PITCH)
        raw.headYaw += relYaw
        raw.headPitch += relPitch

        // Eye-leads-head ocular gaze offset (eyes snap immediately toward target & saccade)
        raw.eyeGazeX = (relYaw * 0.75f + (relYaw - outPose.headYaw) * 1.15f).coerceIn(-1f, 1f)
        raw.eyeGazeY = (relPitch * 0.65f + (relPitch - outPose.headPitch) * 1.0f).coerceIn(-1f, 1f)

        if (!isRobot) {
            raw.twist += relYaw * 0.20f
            raw.pelvisYaw += relYaw * 0.07f
            raw.headRoll += relYaw * 0.06f
        }
        if (target.pitch > MAX_PITCH) raw.lean -= min(0.45f, (target.pitch - MAX_PITCH) * 0.70f)

        // Dance (secondary companion uses complementary counter-phase so they never look cloned)
        val danceTarget = if (beat == null || danceStyle == DanceStyle.NONE || activeAct != null) 0f else 1f
        val dAmt = danceAmount.step(danceTarget, dt)
        if (dAmt > 0.01f && beat != null) {
            val effectiveBeat = if (social.isSecondaryCompanion) beat + 0.5f else beat
            applyDance(raw, danceStyle, effectiveBeat, dAmt, isRobot, social.isSecondaryCompanion)
        }

        // Audio-reactive talk pulse + organic conversational hand gestures (co-speech kinesics)
        if (talkAmplitude > 0.02f) {
            val pulse = talkAmplitude.coerceIn(0f, 1f)
            val gestureSide = sin(tLocal * 2.7f)
            val openScale = 1.0f - proxemicClose * 0.22f
            raw.talkOpen = pulse
            raw.squash += pulse * 0.028f
            raw.headPitch -= pulse * 0.078f
            raw.headRoll += gestureSide * pulse * 0.065f
            raw.bob += pulse * 0.008f
            raw.browLeftLift += pulse * 0.016f
            raw.browRightLift += pulse * 0.013f
            raw.smile = max(raw.smile, 0.48f + pulse * 0.34f)
            if (activeAct == null) {
                raw.armPlus += pulse * (0.28f + 0.14f * max(0f, gestureSide)) * openScale
                raw.armMinus += pulse * (0.20f + 0.14f * max(0f, -gestureSide)) * openScale
                raw.elbowPlus += pulse * 0.55f
                raw.elbowMinus += pulse * 0.42f
                raw.swingPlus -= pulse * 0.26f * openScale
                raw.swingMinus -= pulse * 0.18f * openScale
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
                        raw.eyeLeftOpen = max(0.62f, raw.eyeLeftOpen - 0.24f * inOut)
                        raw.eyeRightOpen = max(0.62f, raw.eyeRightOpen - 0.24f * inOut)
                        raw.browLeftLift = 0.017f * inOut; raw.browRightLift = 0.019f * inOut
                        raw.smile = 0.90f * inOut
                    }
                    Act.GIGGLE -> {
                        val giggleWave = sin(u * PI.toFloat() * 5f) * (1f - u)
                        raw.squash += giggleWave * 0.09f
                        raw.hop += sin(u * PI.toFloat()) * 0.072f
                        raw.headRoll += sin(u * PI.toFloat() * 4f) * 0.15f * (1f - u)
                        raw.twist += giggleWave * 0.10f
                        // Playful happy squint / slight wink asymmetry
                        raw.eyeLeftOpen = 0.30f; raw.eyeRightOpen = 0.38f
                        raw.armPlus += 0.58f * inOut; raw.armMinus += 0.58f * inOut
                        raw.elbowPlus += 0.82f * inOut; raw.elbowMinus += 0.82f * inOut
                        raw.kneePlus += 0.20f * inOut; raw.kneeMinus += 0.20f * inOut
                        raw.browLeftLift = 0.022f; raw.browRightLift = 0.022f; raw.smile = 1.0f
                    }
                    Act.APPEAR -> {
                        raw.squash -= sin(u * PI.toFloat()) * 0.12f
                        val lift = 1.62f * sin(u * PI.toFloat())
                        raw.armPlus += lift; raw.armMinus += lift
                        raw.elbowPlus += 0.48f * inOut; raw.elbowMinus += 0.48f * inOut
                        raw.kneePlus += (1f - u) * 0.22f; raw.kneeMinus += (1f - u) * 0.22f
                        raw.browLeftLift = 0.024f * inOut; raw.browRightLift = 0.024f * inOut; raw.smile = 0.82f * inOut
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
                        raw.browLeftLift = 0.026f * inOut; raw.browRightLift = 0.026f * inOut; raw.smile = 1.0f * inOut
                    }
                    Act.OFFER -> {
                        raw.swingPlus = -1.28f * inOut; raw.swingMinus = -1.28f * inOut
                        raw.armPlus = 0.26f * inOut; raw.armMinus = 0.26f * inOut
                        raw.elbowPlus = 0.70f * inOut; raw.elbowMinus = 0.70f * inOut
                        raw.headPitch -= 0.28f * inOut; raw.lean += 0.10f * inOut
                        raw.browLeftLift = 0.015f * inOut; raw.browRightLift = 0.015f * inOut; raw.smile = 0.74f * inOut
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
                        raw.eyeLeftOpen = 1.18f + mic * 0.16f
                        raw.eyeRightOpen = 1.18f + mic * 0.16f
                        raw.browLeftLift = (0.022f + mic * 0.012f) * enter
                        raw.browRightLift = (0.026f + mic * 0.012f) * enter
                        raw.browLeftTilt = 0.20f * enter
                        raw.browRightTilt = 0.28f * enter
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
                        raw.eyeLeftOpen = 0.72f; raw.eyeRightOpen = 0.78f
                        raw.eyeGazeX = 0.55f * enter; raw.eyeGazeY = 0.45f * enter
                        raw.browLeftLift = 0.016f * enter; raw.browRightLift = 0.004f * enter
                        raw.browLeftTilt = -0.18f * enter; raw.browRightTilt = -0.26f * enter
                    }
                    Act.NAP -> {
                        raw.eyeLeftOpen = 0.06f; raw.eyeRightOpen = 0.06f
                        raw.headPitch = 0.30f * inOut
                        raw.lean = 0.11f * inOut
                        raw.squash = breathPrimary * 0.020f
                        raw.kneePlus = 0.14f * inOut; raw.kneeMinus = 0.14f * inOut
                        raw.elbowPlus = 0.45f * inOut; raw.elbowMinus = 0.45f * inOut
                        raw.browLeftLift = -0.010f * inOut; raw.browRightLift = -0.010f * inOut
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
        outPose.eyeLeftOpen = eyeLeftSpring.step(raw.eyeLeftOpen, dt)
        outPose.eyeRightOpen = eyeRightSpring.step(raw.eyeRightOpen, dt)
        outPose.eyesOpen = (outPose.eyeLeftOpen + outPose.eyeRightOpen) * 0.5f
        outPose.eyeGazeX = eyeGazeXSpring.step(raw.eyeGazeX, dt)
        outPose.eyeGazeY = eyeGazeYSpring.step(raw.eyeGazeY, dt)
        outPose.talkOpen = talkSpring.step(raw.talkOpen, dt)
        outPose.browLeftLift = browLeftLiftSpring.step(raw.browLeftLift, dt)
        outPose.browRightLift = browRightLiftSpring.step(raw.browRightLift, dt)
        outPose.browLeftTilt = browLeftTiltSpring.step(raw.browLeftTilt, dt)
        outPose.browRightTilt = browRightTiltSpring.step(raw.browRightTilt, dt)
        outPose.browLift = (outPose.browLeftLift + outPose.browRightLift) * 0.5f
        outPose.browTilt = (outPose.browLeftTilt + outPose.browRightTilt) * 0.5f
        outPose.smile = smileSpring.step(raw.smile, dt)
        return outPose
    }

    private fun applyDance(p: Pose, style: DanceStyle, beat: Float, a: Float, isRobot: Boolean, isSecondary: Boolean) {
        val ph = beat % 1f
        val bar2 = (beat / 2f) % 1f
        val pulse = sin(ph * PI.toFloat())
        val side = (if (beat.toInt() % 2 == 0) 1f else -1f) * (if (isSecondary) -1f else 1f)
        val twoPi = 2f * PI.toFloat()
        val rollScale = if (isRobot) 1.0f else 0.42f
        val energyMul = if (isSecondary) 0.84f else 1.0f
        p.smile = max(p.smile, 0.72f * a)
        p.browLeftLift += 0.012f * pulse * a
        p.browRightLift += 0.012f * pulse * a

        when (style) {
            DanceStyle.BOUNCE -> {
                p.hop += 0.042f * pulse * a * energyMul
                p.squash += ((1f - pulse) * 0.042f - 0.014f) * a
                p.kneePlus += (1f - pulse) * 0.30f * a
                p.kneeMinus += (1f - pulse) * 0.30f * a
                p.hipShift += 0.016f * side * pulse * a
                p.pelvisYaw += 0.14f * side * pulse * a
                p.twist -= 0.10f * side * pulse * a
                p.armPlus += (if (side > 0) 1.75f else 0.42f) * pulse * a * energyMul
                p.armMinus += (if (side < 0) 1.75f else 0.42f) * pulse * a * energyMul
                p.elbowPlus += (0.50f + 0.34f * pulse) * a
                p.elbowMinus += (0.50f + 0.34f * pulse) * a
                p.headRoll += 0.08f * side * rollScale * a
                p.headPitch += 0.06f * pulse * a
            }
            DanceStyle.SWAY -> {
                val s = sin(bar2 * twoPi) * (if (isSecondary) -0.85f else 1f)
                val sLag = sin(bar2 * twoPi - 0.45f) * (if (isSecondary) -0.85f else 1f)
                p.hipShift += 0.022f * s * a
                p.pelvisTilt -= 0.08f * s * a
                p.pelvisYaw += 0.16f * s * a
                p.roll += 0.10f * s * rollScale * a
                p.twist -= 0.14f * s * a
                p.armPlus += (0.85f + 0.42f * sLag) * a * energyMul
                p.armMinus += (0.85f - 0.42f * sLag) * a * energyMul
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
                p.hop += 0.028f * pulse * a * energyMul
                p.armPlus += 1.32f * a * energyMul; p.armMinus += 1.32f * a * energyMul
                p.elbowPlus += 0.42f * a; p.elbowMinus += 0.42f * a
                p.swingPlus -= 0.36f * a; p.swingMinus -= 0.36f * a
                p.kneePlus += (1f - pulse) * 0.18f * a
                p.kneeMinus += (1f - pulse) * 0.18f * a
                val cycle = beat % 8f
                if (cycle >= 6f) {
                    val u = (cycle - 6f) / 2f
                    val e = u * u * (3f - 2f * u)
                    p.spin += e * twoPi * a * (if (isSecondary) -1f else 1f)
                    p.armPlus += sin(u * PI.toFloat()) * a; p.armMinus += sin(u * PI.toFloat()) * a
                } else {
                    p.roll += 0.055f * side * rollScale * a
                    p.pelvisYaw += 0.10f * side * a
                }
            }
            DanceStyle.ROBOT -> {
                val snap = smoothStep(min(1f, ph * 5.2f)) * a
                when ((beat.toInt() + if (isSecondary) 2 else 0) % 4) {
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
                p.armPlus += (1.08f + sin(ph * twoPi) * 0.40f) * a * energyMul
                p.armMinus += (1.08f + sin(ph * twoPi) * 0.40f) * a * energyMul
                p.elbowPlus += 0.38f * a; p.elbowMinus += 0.38f * a
                p.kneePlus += 0.24f * a; p.kneeMinus += 0.18f * a
                p.pelvisYaw += floatOsc * 0.10f * a * (if (isSecondary) -1f else 1f)
                p.roll += floatOsc * 0.08f * rollScale * a
            }
            DanceStyle.NONE -> Unit
        }
    }
}
