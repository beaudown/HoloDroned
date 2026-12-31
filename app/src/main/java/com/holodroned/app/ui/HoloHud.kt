package com.holodroned.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DevicesFold
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.SportsBaseball
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdate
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
import androidx.compose.material3.LinearProgressIndicator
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
import com.holodroned.app.bridge.UpdateInfo
import com.holodroned.app.core.DanceStyle
import com.holodroned.app.core.Emotion
import com.holodroned.app.core.MotionStyle
import com.holodroned.app.core.TrackingPreset
import com.holodroned.app.core.TrackingSource
import com.holodroned.app.fold.HingeState
import com.holodroned.app.render.BodyStyle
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
    CAST("Avatar", Icons.Rounded.Person),
    STAGE("Stage", Icons.Rounded.AutoAwesome),
    MODES("Modes", Icons.Rounded.GridView),
    VOICE("Voice", Icons.Rounded.GraphicEq),
    HINGE("Screen", Icons.Rounded.DevicesFold)
}

private val GlassStripBg = Color(0xBD070B12)
private val GlassDrawerBg = Color(0xF0080C15)
private val GlassCardBg = Color(0xFF101726)
private val GlassBorder = Color(0x3360A5FA)
private val SubtleBorder = Color(0x1FFFFFFF)
private val CyanGlow = Color(0xFF22D3EE)
private val ListenEmerald = Color(0xFF10F5B8)
private val ThinkViolet = Color(0xFFA855F7)
private val MutedText = Color(0xFF94A3B8)

/**
 * Modern, Reactive, Stealth-Capable 3D-Pure Foldable HUD:
 * - Bottom half (y > 50%) and hinge crease stay 100% free of 2D UI overlays.
 * - Top edge holds an ultra-slim floating strip with a clickable Connection pill,
 *   1-tap Pure Black Void toggle, Full-Screen toggle, Mic, Menu, and Hide-UI control.
 * - Tapping Hide UI smoothly slides the entire bar away into a single tiny, subtle
 *   gray handle pill at the very top edge so the screen is pure black + 3D character(s) only.
 */
@Composable
fun HoloHud(
    hinge: HingeState,
    activeMode: StageMode,
    activeCast: CastMember,
    bodyStyle: BodyStyle,
    motionStyle: MotionStyle,
    stageTheme: StageTheme,
    ambientSound: AmbientSound,
    modelClips: List<String>,
    graphicsQuality: GraphicsQuality,
    batterySaverEnabled: Boolean,
    fullScreenEnabled: Boolean,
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
    installedVersionLabel: String,
    updateInfo: UpdateInfo,
    updateBusy: Boolean,
    updateProgress: Float,
    updateProgressLabel: String,
    trackingPreset: TrackingPreset,
    trackingSource: TrackingSource,
    onSelectMode: (StageMode) -> Unit,
    onSelectCast: (CastMember) -> Unit,
    onSelectBodyStyle: (BodyStyle) -> Unit,
    onSelectMotionStyle: (MotionStyle) -> Unit,
    onSelectTheme: (StageTheme) -> Unit,
    onTogglePureBlack: (Boolean) -> Unit,
    onSelectAmbient: (AmbientSound) -> Unit,
    onPlayClip: (String) -> Unit,
    onRollDie: () -> Unit,
    onSelectQuality: (GraphicsQuality) -> Unit,
    onToggleBatterySaver: (Boolean) -> Unit,
    onToggleFullScreen: (Boolean) -> Unit,
    onQuickConnectToggle: () -> Unit,
    onSendScreenReport: () -> Unit,
    onCheckUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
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
    var hudHidden by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showSeamGuide by remember { mutableStateOf(false) }
    var wsUrl by remember { mutableStateOf(savedWsUrl) }
    LaunchedEffect(savedWsUrl) { if (savedWsUrl.isNotBlank()) wsUrl = savedWsUrl }

    val castList = CastMember.entries
    val castIdx = castList.indexOf(activeCast)
    val isVoiceActive = voicePhase != VoicePhase.IDLE
    val isPureBlack = stageTheme == StageTheme.PURE_BLACK

    val rootMod = if (fullScreenEnabled) Modifier.fillMaxSize() else Modifier.fillMaxSize().statusBarsPadding()

    Box(modifier = rootMod) {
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

        // Stealth Reveal Handle: single tiny subtle gray pill when HUD is hidden
        AnimatedVisibility(
            visible = hudHidden,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 4.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { hudHidden = false }
                    .padding(horizontal = 24.dp, vertical = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0x5594A3B8))
                )
            }
        }

        // Ultra-slim reactive floating top strip (glides smoothly out of view when hidden)
        AnimatedVisibility(
            visible = !hudHidden,
            enter = fadeIn(tween(220)) + slideInVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy)
            ) { -it },
            exit = fadeOut(tween(180)) + slideOutVertically(
                animationSpec = tween(220)
            ) { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp, start = 10.dp, end = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMedium))
                    .horizontalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(22.dp))
                    .background(GlassStripBg)
                    .border(
                        1.dp,
                        when (voicePhase) {
                            VoicePhase.LISTENING -> ListenEmerald.copy(alpha = 0.7f)
                            VoicePhase.THINKING -> ThinkViolet.copy(alpha = 0.7f)
                            else -> SubtleBorder
                        },
                        RoundedCornerShape(22.dp)
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                // Clickable Connection Button (replaces wide text status line)
                val connColor = when {
                    voicePhase == VoicePhase.LISTENING -> ListenEmerald
                    voicePhase == VoicePhase.THINKING -> ThinkViolet
                    mcpConnected -> Color(0xFF22C55E)
                    else -> Color(0xFFF59E0B)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (mcpConnected) Color(0x2622C55E) else Color(0x24F59E0B))
                        .border(1.dp, connColor.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                        .clickable { onQuickConnectToggle() }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(connColor))
                    Text(
                        text = if (mcpConnected) "Mac" else "Connect",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // 1-Tap Pure OLED Black Void Toggle
                StripIconButton(
                    icon = Icons.Rounded.DarkMode,
                    contentDescription = "Pure Black Mode",
                    active = isPureBlack,
                    activeColor = CyanGlow,
                    onClick = { onTogglePureBlack(!isPureBlack) }
                )

                // 1-Tap Full-Screen Immersive Toggle
                StripIconButton(
                    icon = if (fullScreenEnabled) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = "Full Screen",
                    active = fullScreenEnabled,
                    activeColor = CyanGlow,
                    onClick = { onToggleFullScreen(!fullScreenEnabled) }
                )

                // Compact Mic / Talk Pill
                val micBg = when (voicePhase) {
                    VoicePhase.LISTENING -> Color(0xFF059669)
                    VoicePhase.THINKING -> Color(0xFF7C3AED)
                    VoicePhase.SPEAKING -> Color(0xFF0891B2)
                    VoicePhase.IDLE -> Color(0xFF15803D)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(micBg)
                        .clickable { if (voicePhase == VoicePhase.LISTENING) onStopListening() else onPushToTalk() }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Icon(
                        if (voicePhase == VoicePhase.LISTENING) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = "Voice",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    if (isVoiceActive || handsFreeEnabled) {
                        Text(
                            text = when (voicePhase) {
                                VoicePhase.LISTENING -> "Stop"
                                VoicePhase.THINKING -> "Think"
                                VoicePhase.SPEAKING -> "Speak"
                                VoicePhase.IDLE -> "Auto"
                            },
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Compact Menu Pill (shows green badge dot when OTA update is ready)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (showDrawer) Color(0xFF334155) else Color(0xFF2563EB))
                        .clickable { showDrawer = !showDrawer }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(
                        if (showDrawer) Icons.Rounded.Close else Icons.Rounded.Tune,
                        contentDescription = "Menu",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (showDrawer) "Close" else "Menu",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (updateInfo.isNewer && !showDrawer) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(ListenEmerald))
                    }
                }

                // Hide UI smoothly into tiny gray handle
                StripIconButton(
                    icon = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Hide HUD",
                    active = false,
                    activeColor = MutedText,
                    onClick = { showDrawer = false; hudHidden = true }
                )
            }
        }

        // Top-edge transient feedback stack (strictly top half; never crosses hinge)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (hudHidden) 26.dp else 46.dp, start = 16.dp, end = 16.dp)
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
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (fb.ok) ListenEmerald else Color(0xFFF59E0B),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(fb.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        if (fb.detail.isNotBlank()) {
                            Text("• ${fb.detail}", color = MutedText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            if (lastReply.isNotBlank() && !showDrawer && !hudHidden && voicePhase != VoicePhase.LISTENING) {
                Text(
                    text = lastReply,
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(GlassStripBg)
                        .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        // Modern Glassmorphic Slide-Down Menu Sheet (strictly confined to upper half above hinge)
        AnimatedVisibility(
            visible = showDrawer && !hudHidden,
            enter = fadeIn(tween(200)) + slideInVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy)
            ) { -it / 4 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { -it / 4 },
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.46f)
                .padding(top = 48.dp, start = 12.dp, end = 12.dp)
                .align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(22.dp))
                    .background(GlassDrawerBg)
                    .border(1.dp, GlassBorder, RoundedCornerShape(22.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Quick Action Bar + live telemetry pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF060910))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    IconButton(
                        onClick = { onSelectCast(castList[(castIdx - 1 + castList.size) % castList.size]) },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous cast", tint = Color.White)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 2.dp)) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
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
                        modifier = Modifier.size(26.dp)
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
                    Text(
                        text = "${hinge.angleDegrees.toInt()}° • ${liveFps}fps",
                        color = MutedText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }

                // Segmented Tab Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF060910))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    HudTab.entries.forEachIndexed { idx, tab ->
                        val selected = selectedTab == idx
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (selected) Color(0xFF172E4E) else Color.Transparent)
                                .border(
                                    width = if (selected) 1.dp else 0.dp,
                                    color = if (selected) CyanGlow.copy(alpha = 0.65f) else Color.Transparent,
                                    shape = RoundedCornerShape(11.dp)
                                )
                                .clickable { selectedTab = idx }
                                .padding(vertical = 7.dp, horizontal = 3.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                tab.icon,
                                contentDescription = tab.label,
                                tint = if (selected) CyanGlow else MutedText,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = tab.label,
                                color = if (selected) Color.White else MutedText,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Tab Content
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (HudTab.entries[selectedTab]) {
                        HudTab.CAST -> {
                            SectionCard("Body Profile & Movement Feel") {
                                Text("Silhouette", color = MutedText, fontSize = 11.sp)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    BodyStyle.entries.forEach { style ->
                                        SegmentedChoice(
                                            label = style.label,
                                            selected = style == bodyStyle,
                                            onClick = { onSelectBodyStyle(style) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                Text("Gait & Animation Style", color = MutedText, fontSize = 11.sp)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    MotionStyle.entries.forEach { ms ->
                                        SegmentedChoice(
                                            label = if (ms == MotionStyle.NATURAL) "Natural (Fluid)" else "Robot (Bobble)",
                                            selected = ms == motionStyle,
                                            onClick = { onSelectMotionStyle(ms) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            SectionCard("Holographic Cast") {
                                castList.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        pair.forEach { member ->
                                            val isSelected = member == activeCast
                                            Surface(
                                                onClick = { onSelectCast(member) },
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (isSelected) Color(0xFF172B47) else Color(0xFF0A0F1A),
                                                border = BorderStroke(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
                                                    color = if (isSelected) CyanGlow else SubtleBorder
                                                ),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(9.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(26.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(member.bodyRgb[0], member.bodyRgb[1], member.bodyRgb[2]))
                                                            .border(
                                                                2.dp,
                                                                Color(member.accentRgb[0], member.accentRgb[1], member.accentRgb[2]),
                                                                CircleShape
                                                            )
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Column {
                                                        Text(
                                                            text = member.displayName.substringBefore(" ("),
                                                            color = Color.White,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.sp
                                                        )
                                                        Text(
                                                            text = member.displayName.substringAfter("(", "").removeSuffix(")"),
                                                            color = MutedText,
                                                            fontSize = 10.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }

                            ToggleRow("Duet Mode (2 Characters)", duetEnabled, onToggleDuet)
                            ToggleRow("Turntable Showcase Spin", turntableEnabled, onToggleTurntable)
                            if (activeMode == StageMode.MODEL_VIEWER && modelClips.isNotEmpty()) {
                                SectionCard("Embedded Model Clips") {
                                    Row(
                                        Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        modelClips.forEach { clip ->
                                            FilterChip(selected = false, onClick = { onPlayClip(clip) }, label = { Text(clip) })
                                        }
                                    }
                                }
                            }
                            Button(
                                onClick = { showDrawer = false; onPickGlb() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import Custom .GLB / .glTF / .VRM")
                            }
                        }

                        HudTab.STAGE -> {
                            SectionCard("Backdrop & Battery Efficiency") {
                                ToggleRow("Pure OLED Black Void (3D Pop + Battery)", isPureBlack, onTogglePureBlack)
                                ToggleRow("Battery Saver (Adaptive 24–30 FPS)", batterySaverEnabled, onToggleBatterySaver)
                                Text("Stage Theme", color = MutedText, fontSize = 11.sp)
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    StageTheme.entries.forEach { th ->
                                        FilterChip(
                                            selected = th == stageTheme,
                                            onClick = { onSelectTheme(th) },
                                            label = { Text(th.label, fontSize = 12.sp) }
                                        )
                                    }
                                }
                                Text("Graphics Fidelity (${liveFps} FPS)", color = MutedText, fontSize = 11.sp)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    GraphicsQuality.entries.forEach { q ->
                                        SegmentedChoice(
                                            label = q.label,
                                            selected = q == graphicsQuality,
                                            onClick = { onSelectQuality(q) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            SectionCard("Expressions, Dance & Interactive Props") {
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Emotion.entries.forEach { emo ->
                                        FilterChip(
                                            selected = false,
                                            onClick = { onSelectEmotion(emo) },
                                            label = { Text(emo.name.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 12.sp) }
                                        )
                                    }
                                }
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    DanceStyle.entries.forEach { d ->
                                        FilterChip(
                                            selected = d == danceStyle,
                                            onClick = { onSelectDance(d) },
                                            label = { Text(d.label, fontSize = 12.sp) }
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Button(
                                        onClick = onTossOrb,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7490)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.SportsBaseball, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Orb", fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = onSpawnLantern,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Lightbulb, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Lantern", fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = onRollDie,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB45309)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Roll d6", fontSize = 12.sp)
                                    }
                                }
                            }

                            SectionCard("Atmosphere & Motion Effects") {
                                Text("Ambient Soundscape", color = MutedText, fontSize = 11.sp)
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AmbientSound.entries.forEach { amb ->
                                        FilterChip(selected = amb == ambientSound, onClick = { onSelectAmbient(amb) }, label = { Text(amb.label, fontSize = 12.sp) })
                                    }
                                }
                                ToggleRow("Night Light (Warm Dim)", nightLightEnabled, onToggleNightLight)
                                Text("Road Speed: ${speedKmh.toInt()} km/h", color = Color.White, fontSize = 12.sp)
                                Slider(value = speedKmh, onValueChange = onSpeedChange, valueRange = 0f..200f)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TravelDirection.entries.forEach { dir ->
                                        FilterChip(selected = dir == direction, onClick = { onDirectionChange(dir) }, label = { Text(dir.label, fontSize = 12.sp) })
                                    }
                                }
                                Text("Rain / Snow: ${(weather * 100).toInt()}%", color = Color.White, fontSize = 12.sp)
                                Slider(value = weather, onValueChange = onWeatherChange, valueRange = 0f..1f)
                                ToggleRow("Headlights", headlights, onToggleHeadlights)
                            }
                        }

                        HudTab.MODES -> {
                            SectionCard("Stage Experience") {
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
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (isSelected) Color(0xFF172B47) else Color(0xFF0A0F1A),
                                                border = BorderStroke(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
                                                    color = if (isSelected) CyanGlow else SubtleBorder
                                                ),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Column(modifier = Modifier.padding(9.dp)) {
                                                    Text(m.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                    Text(modeSubtitles[m].orEmpty(), color = MutedText, fontSize = 10.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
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
                            SectionCard("Voice & MacBook MCP Link") {
                                ToggleRow("Hands-Free Continuous Conversation", handsFreeEnabled, onToggleHandsFree)
                                Text("Voice Source", color = MutedText, fontSize = 11.sp)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    VoiceSource.entries.forEach { vs ->
                                        FilterChip(selected = vs == voiceSource, onClick = { onSelectVoiceSource(vs) }, label = { Text(vs.label, fontSize = 12.sp) })
                                    }
                                }
                                Text("AI Backend", color = MutedText, fontSize = 11.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AiBackend.entries.forEach { b ->
                                        FilterChip(selected = b == aiBackend, onClick = { onSelectAiBackend(b) }, label = { Text(b.label, fontSize = 12.sp) })
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(value = wsUrl, onValueChange = { wsUrl = it }, singleLine = true, modifier = Modifier.weight(1f))
                                    Button(onClick = { if (mcpConnected) onDisconnectMcp() else onConnectMcp(wsUrl) }) {
                                        Text(if (mcpConnected) "Disconnect" else "Connect", fontSize = 12.sp)
                                    }
                                }
                                Text(
                                    text = "Try saying: \"pure black\", \"switch to adult\", \"robot mode\", \"battery saver\", \"open Spotify\", \"MacBook status\", \"toss an orb\"",
                                    color = MutedText,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        HudTab.HINGE -> {
                            SectionCard("OTA App Updates (LAN & Tailscale)") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Installed: $installedVersionLabel", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    if (updateInfo.isNewer) {
                                        Text(
                                            text = "NEW v${updateInfo.versionName}",
                                            color = ListenEmerald,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                                Text(
                                    text = if (updateBusy && updateProgressLabel.isNotBlank()) updateProgressLabel else updateInfo.statusMessage,
                                    color = MutedText,
                                    fontSize = 11.sp
                                )
                                if (updateBusy) {
                                    LinearProgressIndicator(
                                        progress = { updateProgress.coerceIn(0f, 1f) },
                                        color = CyanGlow,
                                        trackColor = Color(0xFF1E293B),
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = onCheckUpdate,
                                        enabled = !updateBusy,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Check", fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = onInstallUpdate,
                                        enabled = updateInfo.available && !updateBusy,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (updateInfo.isNewer) Color(0xFF059669) else Color(0xFF0E7490)
                                        ),
                                        modifier = Modifier.weight(1.4f)
                                    ) {
                                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(if (updateInfo.isNewer) "Update APK" else "Install Staged", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            SectionCard("Display & 3D Calibration") {
                                ToggleRow("True Full-Screen Immersive Mode", fullScreenEnabled, onToggleFullScreen)
                                Button(
                                    onClick = onSendScreenReport,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7490)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Report Screen Calibration to Mac", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                Text(
                                    text = "Sends exact Fold 8 pixels, DPI, hinge angle, split ratio, and eye coordinates to your Mac MCP server for precision 3D alignment.",
                                    color = MutedText,
                                    fontSize = 11.sp
                                )
                            }

                            SectionCard("Hinge Seam & Eye Tracking") {
                                Text("50% Hinge Split Calibration: ${"%.1f".format(hinge.splitRatio * 100f)}%", color = Color.White, fontSize = 12.sp)
                                Slider(value = hinge.calibrationOffset, onValueChange = onCalibrationChange, valueRange = -0.02f..0.02f)
                                Button(onClick = { showSeamGuide = !showSeamGuide }, shape = RoundedCornerShape(12.dp)) {
                                    Text(if (showSeamGuide) "Hide Neon Seam Line" else "Show Neon Seam Line", fontSize = 12.sp)
                                }
                                Text("Hinge Simulator (${hinge.simulatedAngle?.toInt()?.toString() ?: "Live Sensor"})", color = Color.White, fontSize = 12.sp)
                                Slider(value = hinge.angleDegrees, onValueChange = { onSimAngleChange(it) }, valueRange = 85f..180f)
                                if (hinge.simulatedAngle != null) {
                                    Button(onClick = { onSimAngleChange(null) }, shape = RoundedCornerShape(12.dp)) {
                                        Text("Reset to Live Hinge Sensor", fontSize = 12.sp)
                                    }
                                }
                                Text("Tracking Source & Preset", color = MutedText, fontSize = 11.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TrackingSource.entries.forEach { src ->
                                        FilterChip(selected = src == trackingSource, onClick = { onSelectTrackingSource(src) }, label = { Text(src.label, fontSize = 12.sp) })
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TrackingPreset.entries.forEach { p ->
                                        FilterChip(selected = p == trackingPreset, onClick = { onSelectPreset(p) }, label = { Text(p.label, fontSize = 12.sp) })
                                    }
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
private fun StripIconButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(if (active) activeColor.copy(alpha = 0.22f) else Color(0x18FFFFFF))
            .border(1.dp, if (active) activeColor.copy(alpha = 0.7f) else Color.Transparent, CircleShape)
            .clickable(onClick = onClick)
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (active) activeColor else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(15.dp)
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(GlassCardBg)
            .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title.uppercase(),
            color = CyanGlow,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.9.sp
        )
        content()
    }
}

@Composable
private fun SegmentedChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        color = if (selected) Color(0xFF172B47) else Color(0xFF0A0F1A),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) CyanGlow else SubtleBorder
        ),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) CyanGlow else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
            .clip(RoundedCornerShape(16.dp))
            .background(GlassCardBg)
            .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Column {
            Text(timeText, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            Text(dateText, color = MutedText, fontSize = 10.sp)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0A0F1A))
                .border(1.dp, if (focusRunning) CyanGlow.copy(alpha = 0.7f) else SubtleBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 9.dp, vertical = 5.dp)
        ) {
            Column {
                Text("FOCUS", color = if (focusRunning) CyanGlow else MutedText, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text(timerText, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onToggleFocus, modifier = Modifier.size(28.dp)) {
                Icon(
                    if (focusRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Toggle Focus",
                    tint = CyanGlow,
                    modifier = Modifier.size(17.dp)
                )
            }
            IconButton(onClick = onResetFocus, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reset Focus", tint = MutedText, modifier = Modifier.size(15.dp))
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (mcpConnected) {
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = ListenEmerald, modifier = Modifier.size(12.dp))
                        Text(
                            text = if (mac.batteryPct >= 0) "${mac.batteryPct}% • CPU ${mac.cpuLoad}" else "Mac Online",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "${mac.frontApp} • Vol ${if (mac.muted) "Mute" else "${mac.volumePct}%"}",
                        color = MutedText,
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { onMacAction("volume", "down") }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Rounded.VolumeDown, contentDescription = "Mac Volume Down", tint = Color.White, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = { onMacAction("media", "play_pause") }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Mac Play Pause", tint = ListenEmerald, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = { onMacAction("volume", "up") }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = "Mac Volume Up", tint = Color.White, modifier = Modifier.size(16.dp))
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
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xE607111C))
            .border(1.5.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.18f))
                .border(1.5.dp, accent, CircleShape)
        ) {
            Icon(
                if (phase == VoicePhase.LISTENING) Icons.Rounded.Mic else Icons.Rounded.GraphicEq,
                contentDescription = headline,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
        }

        Column(modifier = Modifier.weight(1f, fill = false)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(accent))
                Text(
                    text = headline,
                    color = accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.0.sp
                )
            }
            Text(
                text = subtitle,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.height(24.dp)
        ) {
            for (i in 0 until 9) {
                val shape = 1f - abs(i - 4) * 0.14f
                val osc = abs(sin(wavePhase + i * 0.75f))
                val energy = if (phase == VoicePhase.THINKING) 0.35f + 0.35f * osc else (0.18f + level * 0.85f) * (0.4f + 0.6f * osc)
                val barDp = (5f + 18f * (energy * shape).coerceIn(0f, 1f)).dp
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(barDp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(accent)
                )
            }
        }

        if (phase == VoicePhase.LISTENING) {
            Surface(
                onClick = onStop,
                shape = RoundedCornerShape(10.dp),
                color = Color(0x33EF4444),
                border = BorderStroke(1.dp, Color(0xAAEF4444))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Stop listening", tint = Color(0xFFFCA5A5), modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Stop", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
            .background(if (active) Color(0xFF0E7490) else Color(0xFF141E30))
            .border(1.dp, if (active) CyanGlow else SubtleBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (active) Color.White else CyanGlow, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A0F1A))
            .padding(horizontal = 11.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
