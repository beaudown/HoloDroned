package com.holodroned.app.fold

import android.app.Activity
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowMetricsCalculator
import com.holodroned.app.core.Presentation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

private val Context.calibrationStore by preferencesDataStore(name = "holodroned_calibration")

data class HingeState(
    val angleDegrees: Float = 180f,
    val splitRatio: Float = 0.50f,
    val calibrationOffset: Float = 0f,
    val isHorizontalHinge: Boolean = true,
    val hasFoldingFeature: Boolean = false,
    val isHalfOpened: Boolean = false,
    val isSeparating: Boolean = false,
    val hingeBoundsLeft: Int = 0,
    val hingeBoundsTop: Int = 0,
    val hingeBoundsRight: Int = 0,
    val hingeBoundsBottom: Int = 0,
    val windowWidthPx: Int = 0,
    val windowHeightPx: Int = 0,
    val presentation: Presentation = Presentation.FLAT_NORMAL,
    val simulatedAngle: Float? = null
) {
    /** True when folded within the 3% degree margin (+/-5.4 deg of 180 deg) around the ideal 115 deg holographic stage angle. */
    val isInHoloSweetSpot: Boolean
        get() = abs(angleDegrees - HingeController.HOLO_SWEET_SPOT_DEG) <= HingeController.HOLO_SWEET_SPOT_MARGIN_DEG

    /** Smooth 0..1 proximity curve rising from unfolded (180 deg) into the 115 deg +/- 5.4 deg holographic sweet spot. */
    val sweetSpotProximity: Float
        get() {
            val d = abs(angleDegrees - HingeController.HOLO_SWEET_SPOT_DEG)
            if (d <= HingeController.HOLO_SWEET_SPOT_MARGIN_DEG) return 1f
            val span = (180f - HingeController.HOLO_SWEET_SPOT_DEG - HingeController.HOLO_SWEET_SPOT_MARGIN_DEG).coerceAtLeast(1f)
            return (1f - ((d - HingeController.HOLO_SWEET_SPOT_MARGIN_DEG) / span)).coerceIn(0f, 1f)
        }
}

class HingeController(
    private val activity: Activity,
    private val scope: CoroutineScope
) : SensorEventListener {

    companion object {
        private val KEY_SPLIT_OFFSET = floatPreferencesKey("hinge_split_offset")
        /** Unfolding to >= 165 deg transitions smoothly to Normal Flat mode (no 3D off-axis effect). */
        const val FLAT_ENTER_DEG = 165f
        /** Folding to <= 156 deg re-enters dual-plane 3D Holo Stage mode (hysteresis prevents flicker). */
        const val STAGE_REENTER_DEG = 156f
        /** Ideal dual-plane holographic tabletop angle. */
        const val HOLO_SWEET_SPOT_DEG = 115f
        /** Exact 3% margin of 180 deg fold travel (+/-5.4 deg -> 109.6..120.4 deg). */
        const val HOLO_SWEET_SPOT_MARGIN_DEG = 5.4f
    }

    private val sensorManager = activity.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val hingeSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE)

    private val _state = MutableStateFlow(HingeState())
    val state: StateFlow<HingeState> = _state.asStateFlow()

    private var smoothedAngle = 180f
    private var hasSensorSample = false
    private var rawSplitRatio = 0.50f
    private var deviceIsFlat = true
    private var featureHalfOpened = false

    fun start() {
        scope.launch {
            val prefs = activity.calibrationStore.data.first()
            val saved = (prefs[KEY_SPLIT_OFFSET] ?: 0f).coerceIn(-0.02f, 0.02f)
            updateSplit(rawSplitRatio, saved, _state.value.isHorizontalHinge, _state.value.hasFoldingFeature, featureHalfOpened)
        }
        hingeSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        observeFoldingFeature()
    }

    fun stop() { sensorManager.unregisterListener(this) }

    fun setCalibrationOffset(offset: Float) {
        val clamped = offset.coerceIn(-0.02f, 0.02f)
        updateSplit(rawSplitRatio, clamped, _state.value.isHorizontalHinge, _state.value.hasFoldingFeature, featureHalfOpened)
        scope.launch { activity.calibrationStore.edit { it[KEY_SPLIT_OFFSET] = clamped } }
    }

    fun setSimulatedAngle(angleDeg: Float?) {
        val nextAngle = angleDeg ?: smoothedAngle
        _state.value = _state.value.copy(
            simulatedAngle = angleDeg,
            angleDegrees = nextAngle,
            presentation = resolvePresentation(nextAngle, _state.value.presentation, angleDeg != null)
        )
    }

    fun updateFlatOrientation(isFlat: Boolean) {
        deviceIsFlat = isFlat
        val s = _state.value
        val angle = s.simulatedAngle ?: smoothedAngle
        _state.value = s.copy(presentation = resolvePresentation(angle, s.presentation, s.simulatedAngle != null))
    }

    private fun observeFoldingFeature() {
        scope.launch {
            WindowInfoTracker.getOrCreate(activity)
                .windowLayoutInfo(activity)
                .collect { info ->
                    val feature = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
                    val bounds = WindowMetricsCalculator.getOrCreate().computeCurrentWindowMetrics(activity).bounds
                    val isHorizontal = feature?.orientation != FoldingFeature.Orientation.VERTICAL
                    val fb = feature?.bounds
                    val ratio = if (fb != null && !fb.isEmpty) {
                        if (isHorizontal && bounds.height() > 0) fb.centerY().toFloat() / bounds.height()
                        else if (!isHorizontal && bounds.width() > 0) fb.centerX().toFloat() / bounds.width()
                        else 0.50f
                    } else 0.50f
                    rawSplitRatio = ratio
                    featureHalfOpened = feature?.state == FoldingFeature.State.HALF_OPENED
                    if (!hasSensorSample) {
                        smoothedAngle = if (featureHalfOpened) 118f else 180f
                    }
                    updateSplit(
                        raw = ratio,
                        offset = _state.value.calibrationOffset,
                        isHorizontal = isHorizontal,
                        hasFeature = feature != null,
                        halfOpened = featureHalfOpened,
                        isSeparating = feature?.isSeparating == true,
                        hbLeft = fb?.left ?: 0,
                        hbTop = fb?.top ?: 0,
                        hbRight = fb?.right ?: 0,
                        hbBottom = fb?.bottom ?: 0,
                        winW = bounds.width(),
                        winH = bounds.height()
                    )
                }
        }
    }

    private fun updateSplit(
        raw: Float,
        offset: Float,
        isHorizontal: Boolean,
        hasFeature: Boolean,
        halfOpened: Boolean,
        isSeparating: Boolean = _state.value.isSeparating,
        hbLeft: Int = _state.value.hingeBoundsLeft,
        hbTop: Int = _state.value.hingeBoundsTop,
        hbRight: Int = _state.value.hingeBoundsRight,
        hbBottom: Int = _state.value.hingeBoundsBottom,
        winW: Int = _state.value.windowWidthPx,
        winH: Int = _state.value.windowHeightPx
    ) {
        val s = _state.value
        val angle = s.simulatedAngle ?: smoothedAngle
        val nextPres = resolvePresentation(
            angleDeg = angle,
            current = s.presentation,
            isSimulated = s.simulatedAngle != null,
            hasFeatureOverride = hasFeature,
            halfOpenedOverride = halfOpened
        )
        _state.value = s.copy(
            angleDegrees = angle,
            splitRatio = (raw + offset).coerceIn(0.45f, 0.55f),
            calibrationOffset = offset,
            isHorizontalHinge = isHorizontal,
            hasFoldingFeature = hasFeature,
            isHalfOpened = halfOpened,
            isSeparating = isSeparating,
            hingeBoundsLeft = hbLeft,
            hingeBoundsTop = hbTop,
            hingeBoundsRight = hbRight,
            hingeBoundsBottom = hbBottom,
            windowWidthPx = winW,
            windowHeightPx = winH,
            presentation = nextPres
        )
    }

    private fun resolvePresentation(
        angleDeg: Float,
        current: Presentation,
        isSimulated: Boolean,
        hasFeatureOverride: Boolean = _state.value.hasFoldingFeature,
        halfOpenedOverride: Boolean = featureHalfOpened
    ): Presentation {
        // Explicit simulator slider always takes priority for testing
        if (isSimulated) {
            return when {
                angleDeg >= FLAT_ENTER_DEG -> Presentation.FLAT_NORMAL
                current == Presentation.FLAT_NORMAL && angleDeg > STAGE_REENTER_DEG -> Presentation.FLAT_NORMAL
                else -> Presentation.STAGE
            }
        }
        // Single flat screen / cover display -> always clean Normal mode
        if (!hasFeatureOverride && !hasSensorSample) {
            return Presentation.FLAT_NORMAL
        }
        // Hardware hinge sensor present -> smooth hysteresis between Normal Flat and 3D Holo Stage
        if (hasSensorSample) {
            return when {
                angleDeg >= FLAT_ENTER_DEG -> Presentation.FLAT_NORMAL
                current == Presentation.FLAT_NORMAL && angleDeg > STAGE_REENTER_DEG -> Presentation.FLAT_NORMAL
                else -> Presentation.STAGE
            }
        }
        // Fallback to Android Jetpack WindowManager FoldingFeature state
        return if (halfOpenedOverride) Presentation.STAGE else Presentation.FLAT_NORMAL
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_HINGE_ANGLE) {
            val raw = event.values[0].coerceIn(0f, 180f)
            smoothedAngle = if (!hasSensorSample) {
                hasSensorSample = true
                raw
            } else {
                smoothedAngle + 0.24f * (raw - smoothedAngle)
            }
            val s = _state.value
            if (s.simulatedAngle == null) {
                _state.value = s.copy(
                    angleDegrees = smoothedAngle,
                    presentation = resolvePresentation(smoothedAngle, s.presentation, isSimulated = false)
                )
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
