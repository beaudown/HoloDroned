package com.holodroned.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DevicesFold
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsBaseball
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.holodroned.app.audio.AiBackend
import com.holodroned.app.audio.AmbientSound
import com.holodroned.app.audio.VoiceSource
import com.holodroned.app.bridge.ActionFeedback
import com.holodroned.app.bridge.MacTelemetry
import com.holodroned.app.core.DanceStyle
import com.holodroned.app.core.Emotion
import com.holodroned.app.core.TrackingPreset
import com.holodroned.app.core.TrackingSource
import com.holodroned.app.fold.HingeState
import com.holodroned.app.render.CastMember
import com.holodroned.app.render.GraphicsQuality
import com.holodroned.app.render.StageMode
import com.holodroned.app.render.StageTheme
import com.holodroned.app.render.TravelDirection
import com.holodroned.app.render.VoicePhase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

enum class HudTab(val label: String, val icon: ImageVector) {
    CAST("Cast", Icons.Rounded.Person),
    STAGE("Stage", Icons.Rounded.AutoAwesome),
    MODES("Modes", Icons.Rounded.GridView),
    VOICE("Voice", Icons.Rounded.GraphicEq),
    HINGE("Hinge", Icons.Rounded.DevicesFold)
}

private val GlassBg = Color(0xCC0B101B)
private val GlassDrawerBg = Color(0xEB0B101B)
private val GlassCardBg = Color(0xFF131B2B)
private val GlassBorder = Color(0x3360A5FA)
private val CyanGlow = Color(0xFF22D3EE)
private val ListenEmerald = Color(0xFF10F5B8)
private val ThinkViolet = Color(0xFFA855F7)
private val MutedText = Color(0xFF94A3B8)

/**
 * 3D-Pure Foldable HUD:
 * - Bottom half (y > 50%) and hinge seam remain 100% free of 2D UI overlays so the
 *   dual-plane off-axis 3D optical illusion stays completely unobstructed.
 * - Top edge holds only the slim status/Talk/Menu bar + transient voice/action capsules.
 * - Slide-down Menu Drawer stays strictly within the top half and houses Cast, Stage,
 *   Modes (including Desk Clock, Pomodoro & MacBook Telemetry/Controls), Voice, and Hinge.
 */
@Composable
fun HoloHud(
    hinge: HingeState,
    activeMode: StageMode,
    activeCast: CastMember,
    stageTheme: StageTheme,
    ambientSound: AmbientSound,
    modelClips: List<String>,
    graphicsQuality: GraphicsQuality,
    liveFps: Int,
    savedWsUrl: String,
    duetEnabled: Boolean,
    turntableEnabled: Boolean,
    nightLightEnabled: Boolean,
    lowerLockout: Boolean,
    focusRunning: Boolean,
    focusSecondsLeft: Int,
    flexDashboardEnabled: Boolean,
    handsFreeEnabled: Boolean,
    danceStyle: DanceStyle,
    speedKmh: Float,
    direction: TravelDirection,
    weather: Float,
    headlights: Boolean,
    voiceSource: VoiceSource,
    aiBackend: AiBackend,
    voicePhase: VoicePhase,
    voiceLevel: Float,
    partialTranscript: String,
    mcpConnected: Boolean,
    lastReply: String,
    macTelemetry: MacTelemetry,
    actionFeedback: ActionFeedback?,
    trackingPreset: TrackingPreset,
    trackingSource: TrackingSource,
    onSelectMode: (StageMode) -> Unit,
    onSelectCast: (CastMember) -> Unit,
    onSelectTheme: (StageTheme) -> Unit,
    onSelectAmbient: (AmbientSound) -> Unit,
    onPlayClip: (String) -> Unit,
    onRollDie: () -> Unit,
    onSelectQuality: (GraphicsQuality) -> Unit,
    onToggleDuet: (Boolean) -> Unit,
    onToggleTurntable: (Boolean) -> Unit,
    onToggleNightLight: (Boolean) -> Unit,
    onToggleLowerLockout: (Boolean) -> Unit,
    onToggleFocus: (Boolean) -> Unit,
    onResetFocus: () -> Unit,
    onToggleFlexDashboard: (Boolean) -> Unit,
    onToggleHandsFree: (Boolean) -> Unit,
    onSelectDance: (DanceStyle) -> Unit,
    onSelectEmotion: (Emotion) -> Unit,
    onSpawnLantern: () -> Unit,
    onTossOrb: () -> Unit,
    onWave: () -> Unit,
    onMacQuickAction: (String, String) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onDirectionChange: (TravelDirection) -> Unit,
    onWeatherChange: (Float) -> Unit,
    onToggleHeadlights: (Boolean) -> Unit,
    onPickGlb: () -> Unit,
    onSelectVoiceSource: (VoiceSource) -> Unit,
    onSelectAiBackend: (AiBackend) -> Unit,
    onPushToTalk: () -> Unit,
    onStopListening: () -> Unit,
    onConnectMcp: (String) -> Unit,
    onDisconnectMcp: () -> Unit,
    onCalibrationChange: (Float) -> Unit,
    onSimAngleChange: (Float?) -> Unit,
    onSelectPreset: (TrackingPreset) -> Unit,
    onSelectTrackingSource: (TrackingSource) -> Unit
) {
    var showDrawer by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showSeamGuide by remember { mutableStateOf(false) }
    var wsUrl by remember { mutableStateOf(savedWsUrl) }
    LaunchedEffect(savedWsUrl) { if (savedWsUrl.isNotBlank()) wsUrl = savedWsUrl }

    val castList = CastMember.entries
    val castIdx = castList.indexOf(activeCast)
    val isVoiceActive = voicePhase != VoicePhase.IDLE
    val focusTag = if (focusRunning) " • %02d:%02d".format(focusSecondsLeft / 60, focusSecondsLeft % 60) else ""

    Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        if (showSeamGuide) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .align(Alignment.Center)
                    .background(CyanGlow)
            )
        }

        if (showDrawer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showDrawer = false }
            )
        }

        // Top glass status & primary action bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(GlassBg)
                    .border(
                        1.dp,
                        when (voicePhase) {
                            VoicePhase.LISTENING -> ListenEmerald.copy(alpha = 0.7f)
                            VoicePhase.THINKING -> ThinkViolet.copy(alpha = 0.7f)
                            else -> GlassBorder
                        },
                        RoundedCornerShape(14.dp)
                    )
                    .clickable { selectedTab = 2; showDrawer = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                voicePhase == VoicePhase.LISTENING -> ListenEmerald
                                voicePhase == VoicePhase.THINKING -> ThinkViolet
                                mcpConnected -> Color(0xFF22C55E)
                                else -> Color(0xFFF59E0B)
                            }
                        )
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "HOLODRONED • ${hinge.angleDegrees.toInt()}° • ${liveFps} FPS • ${activeMode.label}$focusTag",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = if (voicePhase == VoicePhase.LISTENING) onStopListening else onPushToTalk,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = when (voicePhase) {
                            VoicePhase.LISTENING -> Color(0xFF059669)
                            VoicePhase.THINKING -> Color(0xFF7C3AED)
                            VoicePhase.SPEAKING -> Color(0xFF0891B2)
                            VoicePhase.IDLE -> Color(0xFF16A34A)
                        }
                    )
                ) {
                    Icon(
                        if (voicePhase == VoicePhase.LISTENING) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = when (voicePhase) {
                            VoicePhase.LISTENING -> "Listening"
                            VoicePhase.THINKING -> "Thinking"
                            VoicePhase.SPEAKING -> "Speaking"
                            VoicePhase.IDLE -> if (handsFreeEnabled) "Hands-Free" else "Talk"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
                Button(
                    onClick = { showDrawer = !showDrawer },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (showDrawer) Color(0xFF334155) else Color(0xFF2563EB)
                    )
                ) {
                    Icon(
                        if (showDrawer) Icons.Rounded.Close else Icons.Rounded.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(if (showDrawer) "Close" else "Menu", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }

        // Top-edge transient feedback stack (strictly top screen; bottom screen & hinge stay 100% pure 3D)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp, start = 16.dp, end = 16.dp)
        ) {
            AnimatedVisibility(
                visible = !showDrawer && isVoiceActive,
                enter = fadeIn() + slideInVertically { -it / 3 },
                exit = fadeOut() + slideOutVertically { -it / 3 }
            ) {
                ActiveVoiceCapsule(
                    phase = voicePhase,
                    level = voiceLevel,
                    partialTranscript = partialTranscript,
                    actorName = activeCast.displayName.substringBefore(" ("),
                    handsFreeEnabled = handsFreeEnabled,
                    onStop = onStopListening
                )
            }

            AnimatedVisibility(visible = actionFeedback != null && !showDrawer, enter = fadeIn(), exit = fadeOut()) {
                actionFeedback?.let { fb ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xE0071A14))
                            .border(1.dp, if (fb.ok) ListenEmerald else Color(0xFFF59E0B), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (fb.ok) ListenEmerald else Color(0xFFF59E0B),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(fb.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        if (fb.detail.isNotBlank()) {
                            Text("• ${fb.detail}", color = MutedText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            if (lastReply.isNotBlank() && !showDrawer && voicePhase != VoicePhase.LISTENING) {
                Text(
                    text = lastReply,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(GlassBg)
                        .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        // Animated Glassmorphic Slide-Down Menu Drawer
        AnimatedVisibility(
            visible = showDrawer,
            enter = fadeIn() + slideInVertically { -it / 4 },
            exit = fadeOut() + slideOutVertically { -it / 4 },
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.47f)
                .padding(top = 58.dp, start = 14.dp, end = 14.dp)
                .align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(GlassDrawerBg)
                    .border(1.dp, GlassBorder, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Quick Action Strip inside the top-half drawer (keeps the 3D stage & bottom floor completely clean)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF070B13))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    IconButton(
                        onClick = { onSelectCast(castList[(castIdx - 1 + castList.size) % castList.size]) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous cast", tint = Color.White)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(activeCast.accentRgb[0], activeCast.accentRgb[1], activeCast.accentRgb[2]))
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = activeCast.displayName.substringBefore(" ("),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = { onSelectCast(castList[(castIdx + 1) % castList.size]) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Next cast", tint = Color.White)
                    }
                    QuickPillButton(icon = Icons.Rounded.WavingHand, label = "Wave", active = false, onClick = onWave)
                    QuickPillButton(
                        icon = Icons.Rounded.MusicNote,
                        label = if (danceStyle == DanceStyle.NONE) "Dance" else danceStyle.label,
                        active = danceStyle != DanceStyle.NONE,
                        onClick = {
                            onSelectDance(if (danceStyle == DanceStyle.NONE) activeCast.defaultDance else DanceStyle.NONE)
                        }
                    )
                    QuickPillButton(icon = Icons.Rounded.SportsBaseball, label = "Orb", active = false, onClick = onTossOrb)
                    QuickPillButton(icon = Icons.Rounded.Lightbulb, label = "Lantern", active = false, onClick = onSpawnLantern)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF070B13))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    HudTab.entries.forEachIndexed { idx, tab ->
                        val selected = selectedTab == idx
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) Color(0xFF1E3A5F) else Color.Transparent)
                                .border(
                                    width = if (selected) 1.dp else 0.dp,
                                    color = if (selected) CyanGlow.copy(alpha = 0.7f) else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { selectedTab = idx }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                tab.icon,
                                contentDescription = tab.label,
                                tint = if (selected) CyanGlow else MutedText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = tab.label,
                                color = if (selected) Color.White else MutedText,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (HudTab.entries[selectedTab]) {
                        HudTab.CAST -> {
                            Text("Select Holographic Character", color = MutedText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            castList.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { member ->
                                        val isSelected = member == activeCast
                                        Surface(
                                            onClick = { onSelectCast(member) },
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (isSelected) Color(0xFF172B47) else GlassCardBg,
                                            border = BorderStroke(
                                                width = if (isSelected) 1.5.dp else 1.dp,
                                                color = if (isSelected) CyanGlow else Color(0x22FFFFFF)
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(30.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(member.bodyRgb[0], member.bodyRgb[1], member.bodyRgb[2]))
                                                        .border(
                                                            2.5.dp,
                                                            Color(member.accentRgb[0], member.accentRgb[1], member.accentRgb[2]),
                                                            CircleShape
                                                        )
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Column {
                                                    Text(
                                                        text = member.displayName.substringBefore(" ("),
                                                        color = Color.White,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 13.sp
                                                    )
                                                    Text(
                                                        text = member.displayName.substringAfter("(", "").removeSuffix(")"),
                                                        color = MutedText,
                                                        fontSize = 11.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                            ToggleRow("Duet Mode (2 Characters)", duetEnabled, onToggleDuet)
                            ToggleRow("Turntable Showcase Spin", turntableEnabled, onToggleTurntable)
                            if (activeMode == StageMode.MODEL_VIEWER && modelClips.isNotEmpty()) {
                                Text("Embedded Model Animations", color = MutedText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    modelClips.forEach { clip ->
                                        FilterChip(
                                            selected = false,
                                            onClick = { onPlayClip(clip) },
                                            label = { Text(clip) }
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = { showDrawer = false; onPickGlb() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import Custom .GLB / .glTF / .VRM")
                            }
                        }

                        HudTab.STAGE -> {
                            Text("Graphics Fidelity & Efficiency (Dynamic Res)", color = MutedText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GraphicsQuality.entries.forEach { q ->
                                    val selected = q == graphicsQuality
                                    Surface(
                                        onClick = { onSelectQuality(q) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) Color(0xFF172B47) else GlassCardBg,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) CyanGlow else Color(0x22FFFFFF)
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = q.label,
                                                color = if (selected) CyanGlow else Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            Text("3D Stage Theme", color = MutedText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StageTheme.entries.forEach { th ->
                                    FilterChip(
                                        selected = th == stageTheme,
                                        onClick = { onSelectTheme(th) },
                                        label = { Text(th.label) }
                                    )
                                }
                            }

                            Text("Ambient Soundscape", color = MutedText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AmbientSound.entries.forEach { amb ->
                                    FilterChip(
                                        selected = amb == ambientSound,
                                        onClick = { onSelectAmbient(amb) },
                                        label = { Text(amb.label) }
                                    )
                                }
                            }

                            Text("Facial Expression", color = MutedText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Emotion.entries.forEach { emo ->
                                    FilterChip(
                                        selected = false,
                                        onClick = { onSelectEmotion(emo) },
                                        label = { Text(emo.name.lowercase().replaceFirstChar { it.uppercase() }) }
                                    )
                                }
                            }

                            Text("Dance Choreography", color = MutedText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DanceStyle.entries.forEach { d ->
                                    FilterChip(
                                        selected = d == danceStyle,
                                        onClick = { onSelectDance(d) },
                                        label = { Text(d.label) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onTossOrb,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7490)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.SportsBaseball, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Toss Holo-Orb")
                                }
                                Button(
                                    onClick = onSpawnLantern,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Lantern")
                                }
                                Button(
                                    onClick = onRollDie,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB45309)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Roll d6")
                                }
                            }
                            ToggleRow("Night Light (Warm Dim Room)", nightLightEnabled, onToggleNightLight)
                            Text("Real-Object Road Speed: ${speedKmh.toInt()} km/h", color = Color.White, fontSize = 12.sp)
                            Slider(value = speedKmh, onValueChange = onSpeedChange, valueRange = 0f..200f)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TravelDirection.entries.forEach { dir ->
                                    FilterChip(
                                        selected = dir == direction,
                                        onClick = { onDirectionChange(dir) },
                                        label = { Text(dir.label) }
                                    )
                                }
                            }
                            Text("Rain / Snow Intensity: ${(weather * 100).toInt()}%", color = Color.White, fontSize = 12.sp)
                            Slider(value = weather, onValueChange = onWeatherChange, valueRange = 0f..1f)
                            ToggleRow("Headlights (Dark Scenes)", headlights, onToggleHeadlights)
                        }

                        HudTab.MODES -> {
                            Text("Stage Experience Mode", color = MutedText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            val modeSubtitles = mapOf(
                                StageMode.COMPANION to "Interactive holographic buddy",
                                StageMode.REAL_OBJECT to "Speed streaks + lower touch lock",
                                StageMode.FOCUS to "Calm desk timer & nap mode",
                                StageMode.MODEL_VIEWER to "Inspect custom 3D GLB models"
                            )
                            StageMode.entries.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { m ->
                                        val isSelected = m == activeMode
                                        Surface(
                                            onClick = { onSelectMode(m) },
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (isSelected) Color(0xFF172B47) else GlassCardBg,
                                            border = BorderStroke(
                                                width = if (isSelected) 1.5.dp else 1.dp,
                                                color = if (isSelected) CyanGlow else Color(0x22FFFFFF)
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text(m.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                Text(modeSubtitles[m].orEmpty(), color = MutedText, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                            Text("Desk & MacBook Companion (Top-Half Drawer Only)", color = MutedText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            FlexDeskDashboardBar(
                                focusRunning = focusRunning,
                                focusSecondsLeft = focusSecondsLeft,
                                mcpConnected = mcpConnected,
                                mac = macTelemetry,
                                onToggleFocus = { onToggleFocus(!focusRunning) },
                                onResetFocus = onResetFocus,
                                onMacAction = onMacQuickAction
                            )
                            ToggleRow("25-Min Focus Mode (Nap / Wake)", focusRunning, onToggleFocus)
                            ToggleRow("Lower-Half Touch Lockout", lowerLockout, onToggleLowerLockout)
                        }

                        HudTab.VOICE -> {
                            ToggleRow("Hands-Free Continuous Conversation", handsFreeEnabled, onToggleHandsFree)
                            Text("Voice Source", color = MutedText, fontSize = 12.sp)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VoiceSource.entries.forEach { vs ->
                                    FilterChip(selected = vs == voiceSource, onClick = { onSelectVoiceSource(vs) }, label = { Text(vs.label) })
                                }
                            }
                            Text("MacBook AI Backend", color = MutedText, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AiBackend.entries.forEach { b ->
                                    FilterChip(selected = b == aiBackend, onClick = { onSelectAiBackend(b) }, label = { Text(b.label) })
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(value = wsUrl, onValueChange = { wsUrl = it }, singleLine = true, modifier = Modifier.weight(1f))
                                Button(onClick = { if (mcpConnected) onDisconnectMcp() else onConnectMcp(wsUrl) }) {
                                    Text(if (mcpConnected) "Disconnect" else "Connect")
                                }
                            }
                            Text(
                                text = "Voice actions: \"open Spotify\", \"volume up/down/50\", \"pause music\", \"next track\", \"dark mode\", \"MacBook status\", \"take a note...\", \"switch to Cosmo\", \"toss an orb\"",
                                color = MutedText,
                                fontSize = 11.sp
                            )
                        }

                        HudTab.HINGE -> {
                            Text("50% Hinge Split Calibration: ${"%.1f".format(hinge.splitRatio * 100f)}%", color = Color.White, fontSize = 12.sp)
                            Slider(value = hinge.calibrationOffset, onValueChange = onCalibrationChange, valueRange = -0.02f..0.02f)
                            Button(onClick = { showSeamGuide = !showSeamGuide }, shape = RoundedCornerShape(12.dp)) {
                                Text(if (showSeamGuide) "Hide Neon Seam Line" else "Show Neon Seam Line")
                            }
                            Text("Hinge Simulator (${hinge.simulatedAngle?.toInt()?.toString() ?: "Live Sensor"})", color = Color.White, fontSize = 12.sp)
                            Slider(value = hinge.angleDegrees, onValueChange = { onSimAngleChange(it) }, valueRange = 85f..180f)
                            if (hinge.simulatedAngle != null) {
                                Button(onClick = { onSimAngleChange(null) }, shape = RoundedCornerShape(12.dp)) {
                                    Text("Reset to Live Hinge Sensor")
                                }
                            }
                            Text("Tracking Source & Preset", color = MutedText, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TrackingSource.entries.forEach { src ->
                                    FilterChip(selected = src == trackingSource, onClick = { onSelectTrackingSource(src) }, label = { Text(src.label) })
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TrackingPreset.entries.forEach { p ->
                                    FilterChip(selected = p == trackingPreset, onClick = { onSelectPreset(p) }, label = { Text(p.label) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlexDeskDashboardBar(
    focusRunning: Boolean,
    focusSecondsLeft: Int,
    mcpConnected: Boolean,
    mac: MacTelemetry,
    onToggleFocus: () -> Unit,
    onResetFocus: () -> Unit,
    onMacAction: (String, String) -> Unit
) {
    val timeText = remember(mac.timeLabel, focusSecondsLeft) {
        mac.timeLabel.ifBlank { SimpleDateFormat("h:mm a", Locale.US).format(Date()) }
    }
    val dateText = remember { SimpleDateFormat("EEE, MMM d", Locale.US).format(Date()) }
    val mm = (focusSecondsLeft / 60).coerceAtLeast(0)
    val ss = (focusSecondsLeft % 60).coerceAtLeast(0)
    val timerText = "%02d:%02d".format(mm, ss)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xD9080E18))
            .border(1.dp, GlassBorder, RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // Desk Clock
        Column {
            Text(timeText, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            Text(dateText, color = MutedText, fontSize = 11.sp)
        }

        // Pomodoro Focus Timer
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF121A2B))
                .border(1.dp, if (focusRunning) CyanGlow.copy(alpha = 0.7f) else Color(0x22FFFFFF), RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Column {
                Text("FOCUS", color = if (focusRunning) CyanGlow else MutedText, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text(timerText, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onToggleFocus, modifier = Modifier.size(30.dp)) {
                Icon(
                    if (focusRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Toggle Focus",
                    tint = CyanGlow,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onResetFocus, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reset Focus", tint = MutedText, modifier = Modifier.size(16.dp))
            }
        }

        // Live MacBook Pro Telemetry + 1-Tap Media/Volume Controls
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (mcpConnected) {
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = ListenEmerald, modifier = Modifier.size(13.dp))
                        Text(
                            text = if (mac.batteryPct >= 0) "${mac.batteryPct}% • CPU ${mac.cpuLoad}" else "Mac Online",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "${mac.frontApp} • Vol ${if (mac.muted) "Mute" else "${mac.volumePct}%"}",
                        color = MutedText,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { onMacAction("volume", "down") }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.VolumeDown, contentDescription = "Mac Volume Down", tint = Color.White, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { onMacAction("media", "play_pause") }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Mac Play Pause", tint = ListenEmerald, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { onMacAction("volume", "up") }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = "Mac Volume Up", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            } else {
                Text("Mac Offline", color = MutedText, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun ActiveVoiceCapsule(
    phase: VoicePhase,
    level: Float,
    partialTranscript: String,
    actorName: String,
    handsFreeEnabled: Boolean,
    onStop: () -> Unit
) {
    val accent = when (phase) {
        VoicePhase.LISTENING -> ListenEmerald
        VoicePhase.THINKING -> ThinkViolet
        VoicePhase.SPEAKING -> CyanGlow
        VoicePhase.IDLE -> CyanGlow
    }
    val headline = when (phase) {
        VoicePhase.LISTENING -> if (handsFreeEnabled) "LISTENING • HANDS-FREE" else "LISTENING"
        VoicePhase.THINKING -> "THINKING"
        VoicePhase.SPEAKING -> "$actorName SPEAKING"
        VoicePhase.IDLE -> ""
    }
    val subtitle = when (phase) {
        VoicePhase.LISTENING -> if (partialTranscript.isNotBlank()) "\"$partialTranscript\"" else "$actorName is tuned in — speak now..."
        VoicePhase.THINKING -> "Processing on MacBook..."
        VoicePhase.SPEAKING -> "Responding aloud"
        VoicePhase.IDLE -> ""
    }

    val infiniteTransition = rememberInfiniteTransition(label = "voice_wave")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283185f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xE607111C))
            .border(1.5.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.18f))
                .border(1.5.dp, accent, CircleShape)
        ) {
            Icon(
                if (phase == VoicePhase.LISTENING) Icons.Rounded.Mic else Icons.Rounded.GraphicEq,
                contentDescription = headline,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(modifier = Modifier.weight(1f, fill = false)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(accent))
                Text(
                    text = headline,
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.1.sp
                )
            }
            Text(
                text = subtitle,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.height(28.dp)
        ) {
            for (i in 0 until 9) {
                val shape = 1f - abs(i - 4) * 0.14f
                val osc = abs(sin(wavePhase + i * 0.75f))
                val energy = if (phase == VoicePhase.THINKING) 0.35f + 0.35f * osc else (0.18f + level * 0.85f) * (0.4f + 0.6f * osc)
                val barDp = (6f + 22f * (energy * shape).coerceIn(0f, 1f)).dp
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .height(barDp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(accent)
                )
            }
        }

        if (phase == VoicePhase.LISTENING) {
            Surface(
                onClick = onStop,
                shape = RoundedCornerShape(12.dp),
                color = Color(0x33EF4444),
                border = BorderStroke(1.dp, Color(0xAAEF4444))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Stop listening", tint = Color(0xFFFCA5A5), modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Stop", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun QuickPillButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) Color(0xFF0E7490) else Color(0xFF162033))
            .border(1.dp, if (active) CyanGlow else Color(0x28FFFFFF), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (active) Color.White else CyanGlow, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GlassCardBg)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
