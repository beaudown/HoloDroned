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

private val Context.calibrationStore by preferencesDataStore(name = "holodroned_calibration")

data class HingeState(
    val angleDegrees: Float = 115f,
    val splitRatio: Float = 0.50f,
    val calibrationOffset: Float = 0f,
    val isHorizontalHinge: Boolean = true,
    val hasFoldingFeature: Boolean = false,
    val presentation: Presentation = Presentation.STAGE,
    val simulatedAngle: Float? = null
)

class HingeController(
    private val activity: Activity,
    private val scope: CoroutineScope
) : SensorEventListener {

    companion object {
        private val KEY_SPLIT_OFFSET = floatPreferencesKey("hinge_split_offset")
        const val WELL_ENTER_DEG = 172f
        const val STAGE_REENTER_DEG = 162f
    }

    private val sensorManager = activity.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val hingeSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE)

    private val _state = MutableStateFlow(HingeState())
    val state: StateFlow<HingeState> = _state.asStateFlow()

    private var smoothedAngle = 115f
    private var rawSplitRatio = 0.50f
    private var deviceIsFlat = false

    fun start() {
        scope.launch {
            val prefs = activity.calibrationStore.data.first()
            val saved = (prefs[KEY_SPLIT_OFFSET] ?: 0f).coerceIn(-0.02f, 0.02f)
            updateSplit(rawSplitRatio, saved, _state.value.isHorizontalHinge, _state.value.hasFoldingFeature)
        }
        hingeSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        observeFoldingFeature()
    }

    fun stop() { sensorManager.unregisterListener(this) }

    fun setCalibrationOffset(offset: Float) {
        val clamped = offset.coerceIn(-0.02f, 0.02f)
        updateSplit(rawSplitRatio, clamped, _state.value.isHorizontalHinge, _state.value.hasFoldingFeature)
        scope.launch { activity.calibrationStore.edit { it[KEY_SPLIT_OFFSET] = clamped } }
    }

    fun setSimulatedAngle(angleDeg: Float?) {
        val nextAngle = angleDeg ?: smoothedAngle
        _state.value = _state.value.copy(
            simulatedAngle = angleDeg,
            angleDegrees = nextAngle,
            presentation = resolvePresentation(nextAngle, _state.value.presentation)
        )
    }

    fun updateFlatOrientation(isFlat: Boolean) {
        deviceIsFlat = isFlat
        val angle = _state.value.simulatedAngle ?: smoothedAngle
        _state.value = _state.value.copy(presentation = resolvePresentation(angle, _state.value.presentation))
    }

    private fun observeFoldingFeature() {
        scope.launch {
            WindowInfoTracker.getOrCreate(activity)
                .windowLayoutInfo(activity)
                .collect { info ->
                    val feature = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
                    val bounds = WindowMetricsCalculator.getOrCreate().computeCurrentWindowMetrics(activity).bounds
                    val isHorizontal = feature?.orientation != FoldingFeature.Orientation.VERTICAL
                    val ratio = if (feature != null && !feature.bounds.isEmpty) {
                        if (isHorizontal && bounds.height() > 0) feature.bounds.centerY().toFloat() / bounds.height()
                        else if (!isHorizontal && bounds.width() > 0) feature.bounds.centerX().toFloat() / bounds.width()
                        else 0.50f
                    } else 0.50f
                    rawSplitRatio = ratio
                    updateSplit(ratio, _state.value.calibrationOffset, isHorizontal, feature != null)
                }
        }
    }

    private fun updateSplit(raw: Float, offset: Float, isHorizontal: Boolean, hasFeature: Boolean) {
        _state.value = _state.value.copy(
            splitRatio = (raw + offset).coerceIn(0.45f, 0.55f),
            calibrationOffset = offset,
            isHorizontalHinge = isHorizontal,
            hasFoldingFeature = hasFeature
        )
    }

    private fun resolvePresentation(angleDeg: Float, current: Presentation): Presentation {
        if (!_state.value.hasFoldingFeature && _state.value.simulatedAngle == null) {
            return if (deviceIsFlat) Presentation.WELL else Presentation.DIORAMA
        }
        return when {
            angleDeg >= WELL_ENTER_DEG -> if (deviceIsFlat || angleDeg >= 175f) Presentation.WELL else Presentation.DIORAMA
            current != Presentation.STAGE && angleDeg > STAGE_REENTER_DEG -> current
            else -> Presentation.STAGE
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_HINGE_ANGLE) {
            smoothedAngle += 0.2f * (event.values[0] - smoothedAngle)
            if (_state.value.simulatedAngle == null) {
                _state.value = _state.value.copy(
                    angleDegrees = smoothedAngle,
                    presentation = resolvePresentation(smoothedAngle, _state.value.presentation)
                )
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
