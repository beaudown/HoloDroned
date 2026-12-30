package com.holodroned.app.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.math.tan

data class FaceBox(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val yawRad: Float? = null
)

object CameraModel {
    private const val FACE_WIDTH_METERS = 0.15f

    fun faceToEyeLocal(
        box: FaceBox,
        imageWidth: Float,
        imageHeight: Float,
        longSideFovDeg: Float = 100f
    ): Vec3 {
        val longSide = max(imageWidth, imageHeight)
        val focalPx = (longSide * 0.5f) / tan(longSideFovDeg * PI.toFloat() / 360f)
        val sizePx = max(sqrt(box.w * imageWidth * box.h * imageHeight), 1f)
        val z = (focalPx * FACE_WIDTH_METERS / sizePx).coerceIn(0.18f, 1.8f)
        val cx = (box.x + box.w * 0.5f) * imageWidth - imageWidth * 0.5f
        val cy = (box.y + box.h * 0.58f) * imageHeight - imageHeight * 0.5f
        return Vec3(cx * z / focalPx, cy * z / focalPx, z)
    }
}

sealed interface ViewerEvent {
    data class Arrived(val id: Int) : ViewerEvent
    data class SecondArrived(val id: Int) : ViewerEvent
    data class Left(val id: Int) : ViewerEvent
    data class PrimaryChanged(val id: Int) : ViewerEvent
}

data class ViewerTrack(
    val id: Int,
    val filter: OneEuro3 = OneEuro3(0.7f, 0.45f),
    var position: Vec3 = Vec3(0f, 0.2f, 0.45f),
    var hits: Int = 1,
    var lastSeen: Double = 0.0,
    var looking: Boolean = true,
    var lastLooked: Double = 0.0,
    var lookingSince: Double = 0.0,
    var announced: Boolean = false
) {
    val confirmed: Boolean get() = hits >= 3
}

class ViewerTracker {
    companion object {
        const val MAX_VIEWERS = 2
        const val MATCH_DISTANCE = 0.30f
        const val LOST_AFTER = 1.6
        const val SWITCH_LOOK_AWAY = 1.2
        const val SWITCH_NEARER = 1.6
        const val ATTENTION_DWELL = 3.6
        const val NEW_LOOKER_FOCUS = 2.4
    }

    private var nextId = 1
    private val tracks = mutableListOf<ViewerTrack>()
    @Volatile var primaryId: Int? = null; private set
    @Volatile var attentionId: Int? = null; private set
    private var attentionSince: Double = 0.0
    private var nearerCandidateId: Int? = null
    private var nearerSince: Double = 0.0
    private var preset: TrackingPreset = TrackingPreset.BALANCED

    @Synchronized
    fun setPreset(newPreset: TrackingPreset) {
        preset = newPreset
        tracks.forEach { it.filter.applyPreset(newPreset) }
    }

    @Synchronized
    fun update(detections: List<Pair<Vec3, Float?>>, tSec: Double): List<ViewerEvent> {
        val events = mutableListOf<ViewerEvent>()
        val capped = detections.take(4)
        val used = BooleanArray(capped.size)

        for (track in tracks.sortedByDescending { it.lastSeen }) {
            var bestIdx = -1
            var bestDist = MATCH_DISTANCE
            for (i in capped.indices) {
                if (used[i]) continue
                val d = (capped[i].first - track.position).length()
                if (d < bestDist) { bestDist = d; bestIdx = i }
            }
            if (bestIdx >= 0) {
                used[bestIdx] = true
                val (pos, yaw) = capped[bestIdx]
                track.position = track.filter.filter(pos, tSec)
                track.hits++
                track.lastSeen = tSec
                val isLooking = yaw == null || abs(yaw) < 0.55f
                if (isLooking && !track.looking) track.lookingSince = tSec
                if (isLooking) track.lastLooked = tSec
                track.looking = isLooking
                if (track.confirmed && !track.announced) {
                    track.announced = true
                    events += if (tracks.count { it.announced } == 1) ViewerEvent.Arrived(track.id)
                    else ViewerEvent.SecondArrived(track.id)
                }
            }
        }

        val unmatched = capped.indices.filter { !used[it] }.sortedBy { capped[it].first.z }
        for (idx in unmatched) {
            if (tracks.size >= MAX_VIEWERS) break
            val (pos, yaw) = capped[idx]
            val filter = OneEuro3(preset.minCutoff, preset.beta)
            val filtered = filter.filter(pos, tSec)
            val isLooking = yaw == null || abs(yaw) < 0.55f
            tracks += ViewerTrack(
                id = nextId++, filter = filter, position = filtered, lastSeen = tSec,
                looking = isLooking, lastLooked = if (isLooking) tSec else 0.0,
                lookingSince = if (isLooking) tSec else 0.0
            )
        }

        val iter = tracks.iterator()
        while (iter.hasNext()) {
            val tr = iter.next()
            if (tSec - tr.lastSeen > LOST_AFTER) {
                if (tr.announced) events += ViewerEvent.Left(tr.id)
                iter.remove()
            }
        }

        val live = tracks.filter { it.confirmed }
        choosePrimary(live, tSec, events)
        chooseAttention(live, tSec)
        return events
    }

    private fun choosePrimary(live: List<ViewerTrack>, t: Double, events: MutableList<ViewerEvent>) {
        if (live.isEmpty()) { primaryId = null; return }
        val current = live.firstOrNull { it.id == primaryId }
        if (current == null) {
            val chosen = live.minBy { it.position.z }
            primaryId = chosen.id
            events += ViewerEvent.PrimaryChanged(chosen.id)
            return
        }
        val other = live.firstOrNull { it.id != current.id } ?: return
        if (other.looking && !current.looking && (t - current.lastLooked) > SWITCH_LOOK_AWAY) {
            primaryId = other.id; nearerCandidateId = null
            events += ViewerEvent.PrimaryChanged(other.id)
            return
        }
        if (other.position.z < current.position.z * 0.75f) {
            if (nearerCandidateId != other.id) { nearerCandidateId = other.id; nearerSince = t }
            else if (t - nearerSince > SWITCH_NEARER) {
                primaryId = other.id; nearerCandidateId = null
                events += ViewerEvent.PrimaryChanged(other.id)
            }
        } else nearerCandidateId = null
    }

    private fun chooseAttention(live: List<ViewerTrack>, t: Double) {
        if (live.isEmpty()) { attentionId = null; return }
        val lookers = live.filter { it.looking }
        val next = when (lookers.size) {
            0 -> primaryId ?: live.first().id
            1 -> lookers.first().id
            else -> {
                val newest = lookers.maxBy { it.lookingSince }
                if (t - newest.lookingSince < NEW_LOOKER_FOCUS && newest.lookingSince > attentionSince) newest.id
                else {
                    val curr = lookers.firstOrNull { it.id == attentionId }
                    if (curr == null) lookers.first().id
                    else if (t - attentionSince > ATTENTION_DWELL) lookers.first { it.id != curr.id }.id
                    else curr.id
                }
            }
        }
        if (next != attentionId) { attentionId = next; attentionSince = t }
    }

    @Synchronized fun primaryEye(): Vec3? = tracks.firstOrNull { it.id == primaryId }?.position
    @Synchronized fun attentionEye(): Vec3? = tracks.firstOrNull { it.id == attentionId }?.position
    @Synchronized fun activeViewerCount(): Int = tracks.count { it.confirmed }
}

class EyeBlender(initial: Vec3 = Vec3(0f, 0.22f, 0.45f)) {
    private val duration = 0.7
    private var followingId: Int? = null
    private var from: Vec3 = initial
    private var startedAt: Double = 0.0
    var eye: Vec3 = initial; private set

    fun update(targetId: Int?, targetEye: Vec3, tSec: Double): Vec3 {
        if (targetId != followingId) {
            from = eye; startedAt = tSec; followingId = targetId
        }
        val p = ((tSec - startedAt) / duration).toFloat().coerceIn(0f, 1f)
        val e = p * p * (3f - 2f * p)
        eye = from + (targetEye - from) * e
        return eye
    }
}
