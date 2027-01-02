package com.holodroned.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsBaseball
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.holodroned.app.audio.AiBackend
import com.holodroned.app.audio.AmbientSound
import com.holodroned.app.audio.VoiceSource
import com.holodroned.app.bridge.ActionFeedback
import com.holodroned.app.bridge.MacTelemetry
import com.holodroned.app.bridge.UpdateInfo
import com.holodroned.app.core.DanceStyle
import com.holodroned.app.core.Emotion
import com.holodroned.app.core.MotionStyle
import com.holodroned.app.core.Presentation
import com.holodroned.app.core.TrackingPreset
import com.holodroned.app.core.TrackingSource
import com.holodroned.app.fold.HingeState
import com.holodroned.app.render.BodyStyle
import com.holodroned.app.render.CastMember
import com.holodroned.app.render.SkinStyle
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
    LIVE("Live", Icons.Rounded.GraphicEq),
    SYSTEM("System", Icons.Rounded.Settings)
}

// High-Contrast Obsidian Dark Glass & Card Palette
private val GlassStripBg = Color(0xE6070B12)
private val GlassDrawerBg = Color(0xF5080C14)
private val GlassCardBg = Color(0xFF101725)
private val GlassTileBg = Color(0xFF162033)
private val GlassActiveBg = Color(0xFF122B45)
private val GlassBorder = Color(0x4D94A3B8)
private val CardBorder = Color(0x3394A3B8)
private val SubtleBorder = Color(0x29CBD5E1)
private val TextPrimary = Color(0xFFF8FAFC)
private val TextSecondary = Color(0xFFCBD5E1)
private val MutedText = Color(0xFF94A3B8)
private val CyanGlow = Color(0xFF38BDF8)
private val ListenEmerald = Color(0xFF34D399)
private val ThinkViolet = Color(0xFFC084FC)
private val AmberWarn = Color(0xFFFBBF24)
private val RoseStop = Color(0xFFF87171)

/**
 * HoloDroned v9.4 High-Contrast Dark Glass & Card HUD:
 * - Bottom half (y > 50%) and hinge crease remain 100% free of 2D UI overlays when folded.
 * - High-contrast obsidian glass surfaces, clearly delineated cards, larger readable icons & buttons.
 * - Clean 4-tab navigation (Cast, Stage, Live, System) with natural top-to-bottom flow.
 */
@Composable
fun HoloHud(
    hinge: HingeState,
    activeMode: StageMode,
    activeCast: CastMember,
    bodyStyle: BodyStyle,
    skinStyle: SkinStyle,
    motionStyle: MotionStyle,
    stageTheme: StageTheme,
    ambientSound: AmbientSound,
    modelClips: List<String>,
    graphicsQuality: GraphicsQuality,
    batterySaverEnabled: Boolean,
    fullScreenEnabled: Boolean,
    liveFps: Int,
    savedWsUrl: String,
    activeWsUrl: String,
    mcpProbing: Boolean,
    mcpRouteLabel: String,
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
    calibrationStatus: String,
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
    onSelectSkinStyle: (SkinStyle) -> Unit,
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
    onSelectTrackingSource: (TrackingSource) -> Unit,
    onRecenterView: () -> Unit
) {
    var showDrawer by remember { mutableStateOf(false) }
    var hudHidden by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showSeamGuide by remember { mutableStateOf(false) }
    var showAtmosphere by remember { mutableStateOf(false) }
    var showCustomUrl by remember { mutableStateOf(false) }
    var showAdvancedHinge by remember { mutableStateOf(false) }
    var wsUrl by remember { mutableStateOf(savedWsUrl) }
    LaunchedEffect(savedWsUrl) { if (savedWsUrl.isNotBlank()) wsUrl = savedWsUrl }

    val castList = CastMember.entries
    val castIdx = castList.indexOf(activeCast)
    val isVoiceActive = voicePhase != VoicePhase.IDLE
    val isPureBlack = stageTheme == StageTheme.PURE_BLACK
    val isFlatNormal = hinge.presentation == Presentation.FLAT_NORMAL
    val drawerHeightFraction by animateFloatAsState(
        targetValue = if (isFlatNormal) 0.80f else 0.47f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "drawer_height"
    )

    val rootMod = if (fullScreenEnabled) Modifier.fillMaxSize() else Modifier.fillMaxSize().statusBarsPadding()

    Box(modifier = rootMod) {
        HingeSweetSpotGuideOverlay(
            hinge = hinge,
            showDrawer = showDrawer
        )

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

        // Stealth Reveal Handle: crisp dark-glass pull pill when HUD is hidden
        AnimatedVisibility(
            visible = hudHidden,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { hudHidden = false }
                    .padding(horizontal = 28.dp, vertical = 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0x99CBD5E1))
                )
            }
        }

        // Modern High-Contrast Dark Glass Top Control Bar
        AnimatedVisibility(
            visible = !hudHidden,
            enter = fadeIn(tween(220)) + slideInVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy)
            ) { -it },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(220)) { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp, start = 10.dp, end = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier
                    .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMedium))
                    .horizontalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(24.dp))
                    .background(GlassStripBg)
                    .border(
                        1.2.dp,
                        when (voicePhase) {
                            VoicePhase.LISTENING -> ListenEmerald.copy(alpha = 0.85f)
                            VoicePhase.THINKING -> ThinkViolet.copy(alpha = 0.85f)
                            else -> GlassBorder
                        },
                        RoundedCornerShape(24.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                // Smart Auto-Connect Status Pill
                val connColor = when {
                    voicePhase == VoicePhase.LISTENING -> ListenEmerald
                    voicePhase == VoicePhase.THINKING -> ThinkViolet
                    mcpConnected -> ListenEmerald
                    mcpProbing -> CyanGlow
                    else -> AmberWarn
                }
                val connLabel = when {
                    mcpConnected && mcpRouteLabel == "Tailscale" -> "Mac • TS"
                    mcpConnected && mcpRouteLabel == "LAN" -> "Mac • LAN"
                    mcpConnected -> "Mac"
                    mcpProbing -> "Linking"
                    else -> "Connect"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(GlassTileBg)
                        .border(1.2.dp, connColor.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
                        .clickable { onQuickConnectToggle() }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(connColor))
                    Text(connLabel, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }

                // Posture Pill (Normal vs 3D Holo)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isFlatNormal) GlassTileBg else GlassActiveBg)
                        .border(
                            1.2.dp,
                            if (isFlatNormal) CardBorder else CyanGlow.copy(alpha = 0.8f),
                            RoundedCornerShape(18.dp)
                        )
                        .clickable { onSimAngleChange(if (isFlatNormal) 115f else 180f) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = if (isFlatNormal) "Normal" else "3D Holo",
                        color = if (isFlatNormal) TextPrimary else CyanGlow,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Camera Re-Center
                StripIconButton(
                    icon = Icons.Rounded.MyLocation,
                    contentDescription = "Camera Re-Center",
                    active = false,
                    activeColor = CyanGlow,
                    onClick = onRecenterView
                )

                // Pure Black Mode
                StripIconButton(
                    icon = Icons.Rounded.DarkMode,
                    contentDescription = "Pure Black Mode",
                    active = isPureBlack,
                    activeColor = CyanGlow,
                    onClick = { onTogglePureBlack(!isPureBlack) }
                )

                // Full Screen
                StripIconButton(
                    icon = if (fullScreenEnabled) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = "Full Screen",
                    active = fullScreenEnabled,
                    activeColor = CyanGlow,
                    onClick = { onToggleFullScreen(!fullScreenEnabled) }
                )

                // Voice Pill (Dark Glass + Clear Status Accent)
                val micAccent = when (voicePhase) {
                    VoicePhase.LISTENING -> ListenEmerald
                    VoicePhase.THINKING -> ThinkViolet
                    VoicePhase.SPEAKING -> CyanGlow
                    VoicePhase.IDLE -> ListenEmerald
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isVoiceActive) micAccent.copy(alpha = 0.22f) else GlassTileBg)
                        .border(1.2.dp, micAccent.copy(alpha = 0.8f), RoundedCornerShape(18.dp))
                        .clickable { if (voicePhase == VoicePhase.LISTENING) onStopListening() else onPushToTalk() }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Icon(
                        if (voicePhase == VoicePhase.LISTENING) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = "Voice",
                        tint = micAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = when (voicePhase) {
                            VoicePhase.LISTENING -> "Stop"
                            VoicePhase.THINKING -> "Think"
                            VoicePhase.SPEAKING -> "Speak"
                            VoicePhase.IDLE -> if (handsFreeEnabled) "Auto" else "Talk"
                        },
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Menu Toggle Pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (showDrawer) CyanGlow else GlassActiveBg)
                        .border(1.2.dp, CyanGlow, RoundedCornerShape(18.dp))
                        .clickable { showDrawer = !showDrawer }
                        .padding(horizontal = 13.dp, vertical = 7.dp)
                ) {
                    Icon(
                        if (showDrawer) Icons.Rounded.Close else Icons.Rounded.Tune,
                        contentDescription = "Menu",
                        tint = if (showDrawer) Color(0xFF061018) else CyanGlow,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        if (showDrawer) "Close" else "Menu",
                        color = if (showDrawer) Color(0xFF061018) else TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (updateInfo.isNewer && !showDrawer) {
                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(ListenEmerald))
                    }
                }

                // Hide HUD
                StripIconButton(
                    icon = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Hide HUD",
                    active = false,
                    activeColor = TextSecondary,
                    onClick = { showDrawer = false; hudHidden = true }
                )
            }
        }

        // Top-edge transient feedback stack (never crosses hinge)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (hudHidden) 30.dp else 62.dp, start = 16.dp, end = 16.dp)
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

            AnimatedVisibility(visible = actionFeedback != null, enter = fadeIn(), exit = fadeOut()) {
                actionFeedback?.let { fb ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(GlassDrawerBg)
                            .border(1.2.dp, if (fb.ok) ListenEmerald else AmberWarn, RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (fb.ok) ListenEmerald else AmberWarn,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(fb.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        if (fb.detail.isNotBlank()) {
                            Text("• ${fb.detail}", color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            if (lastReply.isNotBlank() && !showDrawer && !hudHidden && voicePhase != VoicePhase.LISTENING) {
                Text(
                    text = lastReply,
                    color = TextPrimary,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(GlassDrawerBg)
                        .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                )
            }
        }

        // Modern High-Contrast Dark Glass Card Drawer (strictly upper half when folded)
        AnimatedVisibility(
            visible = showDrawer && !hudHidden,
            enter = fadeIn(tween(190)) + slideInVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy)
            ) { -it / 4 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(170)) { -it / 4 },
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(drawerHeightFraction)
                .padding(top = 62.dp, start = 12.dp, end = 12.dp)
                .align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .background(GlassDrawerBg)
                    .border(1.4.dp, GlassBorder, RoundedCornerShape(24.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // High-Contrast 4-Tab Glass Navigation
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(GlassCardBg)
                        .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HudTab.entries.forEachIndexed { idx, tab ->
                        val selected = selectedTab == idx
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) CyanGlow else Color.Transparent)
                                .clickable { selectedTab = idx }
                                .padding(vertical = 9.dp, horizontal = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                tab.icon,
                                contentDescription = tab.label,
                                tint = if (selected) Color(0xFF061018) else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = tab.label,
                                color = if (selected) Color(0xFF061018) else TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            if (tab == HudTab.SYSTEM && updateInfo.isNewer) {
                                Spacer(Modifier.width(5.dp))
                                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(ListenEmerald))
                            }
                        }
                    }
                }

                // Scrollable Card Body
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (HudTab.entries[selectedTab]) {
                        HudTab.CAST -> {
                            // Active Companion Card + Quick Wave / Dance
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(GlassCardBg)
                                    .border(1.2.dp, CardBorder, RoundedCornerShape(18.dp))
                                    .padding(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    StripIconButton(
                                        icon = Icons.Rounded.ChevronLeft,
                                        contentDescription = "Previous Companion",
                                        active = false,
                                        activeColor = CyanGlow,
                                        onClick = { onSelectCast(castList[(castIdx - 1 + castList.size) % castList.size]) }
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(Color(activeCast.accentRgb[0], activeCast.accentRgb[1], activeCast.accentRgb[2]))
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        activeCast.displayName,
                                        color = TextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    StripIconButton(
                                        icon = Icons.Rounded.ChevronRight,
                                        contentDescription = "Next Companion",
                                        active = false,
                                        activeColor = CyanGlow,
                                        onClick = { onSelectCast(castList[(castIdx + 1) % castList.size]) }
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    QuickPillButton(Icons.Rounded.WavingHand, "Wave", false, onWave)
                                    QuickPillButton(
                                        Icons.Rounded.MusicNote,
                                        if (danceStyle == DanceStyle.NONE) "Dance" else danceStyle.label,
                                        danceStyle != DanceStyle.NONE
                                    ) {
                                        onSelectDance(if (danceStyle == DanceStyle.NONE) activeCast.defaultDance else DanceStyle.NONE)
                                    }
                                }
                            }

                            // 2-Column Spacious Companion Card Grid
                            SectionCard("Companions (${castList.size})") {
                                castList.chunked(2).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        rowItems.forEach { member ->
                                            val isSelected = member == activeCast
                                            Surface(
                                                onClick = { onSelectCast(member) },
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (isSelected) GlassActiveBg else GlassTileBg,
                                                border = BorderStroke(
                                                    width = if (isSelected) 1.6.dp else 1.dp,
                                                    color = if (isSelected) CyanGlow else SubtleBorder
                                                ),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(28.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(member.bodyRgb[0], member.bodyRgb[1], member.bodyRgb[2]))
                                                            .border(
                                                                2.dp,
                                                                Color(member.accentRgb[0], member.accentRgb[1], member.accentRgb[2]),
                                                                CircleShape
                                                            )
                                                    )
                                                    Spacer(Modifier.width(10.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                            Text(
                                                                text = member.displayName.substringBefore(" ("),
                                                                color = TextPrimary,
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 14.sp,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            if (member.isNew) {
                                                                Text("NEW", color = ListenEmerald, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                                            }
                                                        }
                                                        Text(
                                                            text = member.displayName.substringAfter("(", "").removeSuffix(")"),
                                                            color = TextSecondary,
                                                            fontSize = 11.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (rowItems.size < 2) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }

                            // Style, Skin & Motion Card
                            SectionCard("Silhouette, Skin & Movement") {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BodyStyle.entries.forEach { style ->
                                        SegmentedChoice(style.label, style == bodyStyle, { onSelectBodyStyle(style) }, Modifier.weight(1f))
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SkinStyle.entries.forEach { skin ->
                                        SegmentedChoice(skin.label, skin == skinStyle, { onSelectSkinStyle(skin) }, Modifier.weight(1f))
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MotionStyle.entries.forEach { ms ->
                                        SegmentedChoice(
                                            if (ms == MotionStyle.NATURAL) "Natural" else "Robot",
                                            ms == motionStyle,
                                            { onSelectMotionStyle(ms) },
                                            Modifier.weight(1f)
                                        )
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CompactToggleChip("Duet (x2)", duetEnabled, { onToggleDuet(!duetEnabled) }, Modifier.weight(1f))
                                    CompactToggleChip("Turntable", turntableEnabled, { onToggleTurntable(!turntableEnabled) }, Modifier.weight(1f))
                                    CompactToggleChip("Import .GLB", false, { showDrawer = false; onPickGlb() }, Modifier.weight(1f))
                                }
                                if (activeMode == StageMode.MODEL_VIEWER && modelClips.isNotEmpty()) {
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        modelClips.forEach { clip ->
                                            GlassChip(label = clip, selected = false, onClick = { onPlayClip(clip) })
                                        }
                                    }
                                }
                            }
                        }

                        HudTab.STAGE -> {
                            SectionCard("Look & Performance") {
                                ToggleRow("Pure OLED Black Void", isPureBlack, onTogglePureBlack)
                                ToggleRow("Battery Saver (Adaptive FPS)", batterySaverEnabled, onToggleBatterySaver)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StageTheme.entries.forEach { th ->
                                        GlassChip(label = th.label, selected = th == stageTheme, onClick = { onSelectTheme(th) })
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GraphicsQuality.entries.forEach { q ->
                                        SegmentedChoice(q.label, q == graphicsQuality, { onSelectQuality(q) }, Modifier.weight(1f))
                                    }
                                }
                            }

                            SectionCard("Express & Play") {
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Emotion.entries.forEach { emo ->
                                        GlassChip(
                                            label = emo.name.lowercase().replaceFirstChar { it.uppercase() },
                                            selected = false,
                                            onClick = { onSelectEmotion(emo) }
                                        )
                                    }
                                }
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DanceStyle.entries.forEach { d ->
                                        GlassChip(label = d.label, selected = d == danceStyle, onClick = { onSelectDance(d) })
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GlassActionButton(
                                        label = "Toss Orb",
                                        icon = Icons.Rounded.SportsBaseball,
                                        accentColor = CyanGlow,
                                        onClick = onTossOrb,
                                        modifier = Modifier.weight(1f)
                                    )
                                    GlassActionButton(
                                        label = "Lantern",
                                        icon = Icons.Rounded.Lightbulb,
                                        accentColor = AmberWarn,
                                        onClick = onSpawnLantern,
                                        modifier = Modifier.weight(1f)
                                    )
                                    GlassActionButton(
                                        label = "Roll d6",
                                        icon = Icons.Rounded.AutoAwesome,
                                        accentColor = ListenEmerald,
                                        onClick = onRollDie,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            CollapsibleSection("Atmosphere, Audio & Road Effects", showAtmosphere, { showAtmosphere = !showAtmosphere }) {
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AmbientSound.entries.forEach { amb ->
                                        GlassChip(label = amb.label, selected = amb == ambientSound, onClick = { onSelectAmbient(amb) })
                                    }
                                }
                                ToggleRow("Night Light (Warm Dim)", nightLightEnabled, onToggleNightLight)
                                Text("Road Speed: ${speedKmh.toInt()} km/h", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                DarkSlider(value = speedKmh, onValueChange = onSpeedChange, valueRange = 0f..200f)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TravelDirection.entries.forEach { dir ->
                                        GlassChip(label = dir.label, selected = dir == direction, onClick = { onDirectionChange(dir) })
                                    }
                                }
                                Text("Rain / Snow: ${(weather * 100).toInt()}%", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                DarkSlider(value = weather, onValueChange = onWeatherChange, valueRange = 0f..1f)
                                ToggleRow("Headlights", headlights, onToggleHeadlights)
                            }
                        }

                        HudTab.LIVE -> {
                            SectionCard("MacBook Auto-Link (Tailscale + LAN)") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when {
                                                mcpConnected -> "Connected via $mcpRouteLabel"
                                                mcpProbing -> "Probing Tailscale & Local LAN..."
                                                else -> "Offline — tap Connect"
                                            },
                                            color = if (mcpConnected) ListenEmerald else if (mcpProbing) CyanGlow else AmberWarn,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = activeWsUrl.ifBlank { savedWsUrl },
                                            color = TextSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    GlassActionButton(
                                        label = if (mcpConnected) "Disconnect" else "Connect",
                                        icon = null,
                                        accentColor = if (mcpConnected) RoseStop else ListenEmerald,
                                        highlighted = !mcpConnected,
                                        onClick = { if (mcpConnected) onDisconnectMcp() else onQuickConnectToggle() }
                                    )
                                }
                                ToggleRow("Hands-Free Continuous Voice", handsFreeEnabled, onToggleHandsFree)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    VoiceSource.entries.forEach { vs ->
                                        GlassChip(label = vs.label, selected = vs == voiceSource, onClick = { onSelectVoiceSource(vs) })
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AiBackend.entries.forEach { b ->
                                        GlassChip(label = b.label, selected = b == aiBackend, onClick = { onSelectAiBackend(b) })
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

                            SectionCard("Stage Mode") {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StageMode.entries.forEach { m ->
                                        SegmentedChoice(
                                            label = m.label.substringBefore(" "),
                                            selected = m == activeMode,
                                            onClick = { onSelectMode(m) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                ToggleRow("Lower-Half Touch Lockout", lowerLockout, onToggleLowerLockout)
                            }

                            CollapsibleSection("Custom Server URL Override", showCustomUrl, { showCustomUrl = !showCustomUrl }) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = wsUrl,
                                        onValueChange = { wsUrl = it },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = TextPrimary,
                                            unfocusedTextColor = TextPrimary,
                                            focusedBorderColor = CyanGlow,
                                            unfocusedBorderColor = GlassBorder,
                                            focusedContainerColor = GlassTileBg,
                                            unfocusedContainerColor = GlassTileBg,
                                            cursorColor = CyanGlow
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    GlassActionButton(
                                        label = "Save",
                                        icon = null,
                                        accentColor = CyanGlow,
                                        highlighted = true,
                                        onClick = { onConnectMcp(wsUrl) }
                                    )
                                }
                            }
                        }

                        HudTab.SYSTEM -> {
                            SectionCard("OTA App Updates (Tailscale & LAN)") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Installed: $installedVersionLabel", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    if (updateInfo.isNewer) {
                                        Text("NEW v${updateInfo.versionName}", color = ListenEmerald, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                                Text(
                                    text = if (updateBusy && updateProgressLabel.isNotBlank()) updateProgressLabel else updateInfo.statusMessage,
                                    color = TextSecondary,
                                    fontSize = 13.sp
                                )
                                if (updateBusy) {
                                    LinearProgressIndicator(
                                        progress = { updateProgress.coerceIn(0f, 1f) },
                                        color = CyanGlow,
                                        trackColor = GlassTileBg,
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                    )
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    GlassActionButton(
                                        label = "Check",
                                        icon = Icons.Rounded.Refresh,
                                        accentColor = CyanGlow,
                                        enabled = !updateBusy,
                                        onClick = onCheckUpdate,
                                        modifier = Modifier.weight(1f)
                                    )
                                    GlassActionButton(
                                        label = if (updateInfo.isNewer) "Update APK" else "Install Staged",
                                        icon = Icons.Rounded.SystemUpdate,
                                        accentColor = if (updateInfo.isNewer) ListenEmerald else CyanGlow,
                                        highlighted = updateInfo.isNewer,
                                        enabled = updateInfo.available && !updateBusy,
                                        onClick = onInstallUpdate,
                                        modifier = Modifier.weight(1.35f)
                                    )
                                }
                            }

                            SectionCard("Display & Calibration (${if (isFlatNormal) "Normal" else "3D Holo"} • ${hinge.angleDegrees.toInt()}° • ${liveFps} FPS)") {
                                ToggleRow("True Full-Screen Immersive Mode", fullScreenEnabled, onToggleFullScreen)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    GlassActionButton(
                                        label = "Re-Center Cam",
                                        icon = Icons.Rounded.MyLocation,
                                        accentColor = CyanGlow,
                                        onClick = onRecenterView,
                                        modifier = Modifier.weight(1f)
                                    )
                                    GlassActionButton(
                                        label = "Send Calibration",
                                        icon = Icons.Rounded.Send,
                                        accentColor = ListenEmerald,
                                        highlighted = true,
                                        onClick = onSendScreenReport,
                                        modifier = Modifier.weight(1.2f)
                                    )
                                }
                                Text(
                                    text = calibrationStatus,
                                    color = if (calibrationStatus.startsWith("Saved") || calibrationStatus.startsWith("Calibrated")) ListenEmerald else if (calibrationStatus.startsWith("Offline")) AmberWarn else TextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            CollapsibleSection("Advanced Hinge & Eye Tracking", showAdvancedHinge, { showAdvancedHinge = !showAdvancedHinge }) {
                                Text("50% Hinge Split: ${"%.1f".format(hinge.splitRatio * 100f)}%", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                DarkSlider(value = hinge.calibrationOffset, onValueChange = onCalibrationChange, valueRange = -0.02f..0.02f)
                                GlassActionButton(
                                    label = if (showSeamGuide) "Hide Seam Guide" else "Show Seam Guide",
                                    icon = null,
                                    accentColor = CyanGlow,
                                    onClick = { showSeamGuide = !showSeamGuide },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text("Hinge Simulator (${hinge.simulatedAngle?.toInt()?.toString() ?: "Live Sensor"})", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                DarkSlider(value = hinge.angleDegrees, onValueChange = { onSimAngleChange(it) }, valueRange = 85f..180f)
                                if (hinge.simulatedAngle != null) {
                                    GlassActionButton(
                                        label = "Reset to Live Hinge Sensor",
                                        icon = Icons.Rounded.Refresh,
                                        accentColor = AmberWarn,
                                        onClick = { onSimAngleChange(null) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TrackingSource.entries.forEach { src ->
                                        GlassChip(label = src.label, selected = src == trackingSource, onClick = { onSelectTrackingSource(src) })
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TrackingPreset.entries.forEach { p ->
                                        GlassChip(label = p.label, selected = p == trackingPreset, onClick = { onSelectPreset(p) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Reactive Flat-Mode Bottom Companion Glass Dock (auto-hides when folded into 3D Holo Stage)
        AnimatedVisibility(
            visible = isFlatNormal && !showDrawer && !hudHidden,
            enter = fadeIn(tween(240)) + slideInVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy)
            ) { it / 2 },
            exit = fadeOut(tween(170)) + slideOutVertically(tween(200)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp, start = 14.dp, end = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(GlassStripBg)
                    .border(1.2.dp, GlassBorder, RoundedCornerShape(24.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (mcpConnected) ListenEmerald else AmberWarn)
                        )
                        Text(
                            text = activeCast.displayName.substringBefore(" ("),
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (mcpConnected) "• $mcpRouteLabel" else "• Offline",
                            color = if (mcpConnected) ListenEmerald else TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = if (mcpConnected && macTelemetry.batteryPct >= 0) {
                            "Mac ${macTelemetry.batteryPct}% • ${macTelemetry.frontApp} • Vol ${if (macTelemetry.muted) "Mute" else "${macTelemetry.volumePct}%"}"
                        } else if (mcpConnected) {
                            "MacBook Linked • Drag to orbit"
                        } else {
                            "Normal View • Fold for 3D Holo Stage"
                        },
                        color = TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (mcpConnected) {
                        StripIconButton(
                            icon = Icons.Rounded.VolumeDown,
                            contentDescription = "Mac Volume Down",
                            active = false,
                            activeColor = CyanGlow,
                            onClick = { onMacQuickAction("volume", "down") }
                        )
                        StripIconButton(
                            icon = Icons.Rounded.PlayArrow,
                            contentDescription = "Mac Play Pause",
                            active = false,
                            activeColor = ListenEmerald,
                            onClick = { onMacQuickAction("media", "play_pause") }
                        )
                        StripIconButton(
                            icon = Icons.Rounded.VolumeUp,
                            contentDescription = "Mac Volume Up",
                            active = false,
                            activeColor = CyanGlow,
                            onClick = { onMacQuickAction("volume", "up") }
                        )
                    }
                    StripIconButton(
                        icon = Icons.Rounded.MyLocation,
                        contentDescription = "Camera Re-Center",
                        active = false,
                        activeColor = CyanGlow,
                        onClick = onRecenterView
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (voicePhase == VoicePhase.LISTENING) RoseStop else CyanGlow)
                            .clickable { if (voicePhase == VoicePhase.LISTENING) onStopListening() else onPushToTalk() }
                            .padding(horizontal = 13.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            if (voicePhase == VoicePhase.LISTENING) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = "Talk",
                            tint = Color(0xFF061018),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (voicePhase == VoicePhase.LISTENING) "Stop" else "Talk",
                            color = Color(0xFF061018),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) GlassActiveBg else GlassTileBg,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) CyanGlow else SubtleBorder
        ),
        modifier = Modifier.heightIn(min = 40.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) CyanGlow else TextPrimary,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GlassActionButton(
    label: String,
    icon: ImageVector?,
    accentColor: Color,
    highlighted: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = when {
        !enabled -> GlassTileBg.copy(alpha = 0.45f)
        highlighted -> accentColor
        else -> GlassTileBg
    }
    val fg = when {
        !enabled -> MutedText
        highlighted -> Color(0xFF061018)
        else -> TextPrimary
    }
    val borderCol = if (enabled) accentColor.copy(alpha = if (highlighted) 1f else 0.7f) else SubtleBorder

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(13.dp),
        color = bg,
        border = BorderStroke(1.3.dp, borderCol),
        modifier = modifier.heightIn(min = 46.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = label,
                    tint = if (highlighted) fg else accentColor.copy(alpha = if (enabled) 1f else 0.45f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = label,
                color = fg,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DarkSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        colors = SliderDefaults.colors(
            thumbColor = CyanGlow,
            activeTrackColor = CyanGlow,
            inactiveTrackColor = GlassTileBg
        )
    )
}

@Composable
private fun CollapsibleSection(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(GlassCardBg)
            .border(1.2.dp, CardBorder, RoundedCornerShape(18.dp))
            .animateContentSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title.uppercase(),
                color = if (expanded) CyanGlow else TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp
            )
            Icon(
                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = title,
                tint = if (expanded) CyanGlow else TextSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
        if (expanded) content()
    }
}

@Composable
private fun CompactToggleChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(13.dp),
        color = if (active) GlassActiveBg else GlassTileBg,
        border = BorderStroke(if (active) 1.5.dp else 1.dp, if (active) CyanGlow else SubtleBorder),
        modifier = modifier.heightIn(min = 44.dp)
    ) {
        Box(modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = if (active) CyanGlow else TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
            .size(38.dp)
            .clip(CircleShape)
            .background(if (active) activeColor.copy(alpha = 0.24f) else GlassTileBg)
            .border(1.2.dp, if (active) activeColor else SubtleBorder, CircleShape)
            .clickable(onClick = onClick)
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (active) activeColor else TextPrimary,
            modifier = Modifier.size(20.dp)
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
            .clip(RoundedCornerShape(18.dp))
            .background(GlassCardBg)
            .border(1.2.dp, CardBorder, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title.uppercase(),
            color = CyanGlow,
            fontSize = 12.sp,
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
        shape = RoundedCornerShape(13.dp),
        color = if (selected) GlassActiveBg else GlassTileBg,
        border = BorderStroke(
            width = if (selected) 1.6.dp else 1.dp,
            color = if (selected) CyanGlow else SubtleBorder
        ),
        modifier = modifier.heightIn(min = 44.dp)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) CyanGlow else TextPrimary,
                fontSize = 13.sp,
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
            .clip(RoundedCornerShape(18.dp))
            .background(GlassCardBg)
            .border(1.2.dp, CardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Column {
            Text(timeText, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            Text(dateText, color = TextSecondary, fontSize = 12.sp)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(GlassTileBg)
                .border(1.2.dp, if (focusRunning) CyanGlow else SubtleBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column {
                Text("FOCUS", color = if (focusRunning) CyanGlow else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                Text(timerText, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onToggleFocus, modifier = Modifier.size(34.dp)) {
                Icon(
                    if (focusRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Toggle Focus",
                    tint = CyanGlow,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(onClick = onResetFocus, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reset Focus", tint = TextSecondary, modifier = Modifier.size(18.dp))
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (mcpConnected) {
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = ListenEmerald, modifier = Modifier.size(15.dp))
                        Text(
                            text = if (mac.batteryPct >= 0) "${mac.batteryPct}% • CPU ${mac.cpuLoad}" else "Mac Online",
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "${mac.frontApp} • Vol ${if (mac.muted) "Mute" else "${mac.volumePct}%"}",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StripIconButton(Icons.Rounded.VolumeDown, "Mac Volume Down", false, CyanGlow) { onMacAction("volume", "down") }
                StripIconButton(Icons.Rounded.PlayArrow, "Mac Play Pause", false, ListenEmerald) { onMacAction("media", "play_pause") }
                StripIconButton(Icons.Rounded.VolumeUp, "Mac Volume Up", false, CyanGlow) { onMacAction("volume", "up") }
            } else {
                Text("Mac Offline", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
            .background(GlassDrawerBg)
            .border(1.5.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.18f))
                .border(1.5.dp, accent, CircleShape)
        ) {
            Icon(
                if (phase == VoicePhase.LISTENING) Icons.Rounded.Mic else Icons.Rounded.GraphicEq,
                contentDescription = headline,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }

        Column(modifier = Modifier.weight(1f, fill = false)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(accent))
                Text(headline, color = accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.0.sp)
            }
            Text(subtitle, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.height(26.dp)
        ) {
            for (i in 0 until 9) {
                val shape = 1f - abs(i - 4) * 0.14f
                val osc = abs(sin(wavePhase + i * 0.75f))
                val energy = if (phase == VoicePhase.THINKING) 0.35f + 0.35f * osc else (0.18f + level * 0.85f) * (0.4f + 0.6f * osc)
                val barDp = (6f + 19f * (energy * shape).coerceIn(0f, 1f)).dp
                Box(modifier = Modifier.width(3.dp).height(barDp).clip(RoundedCornerShape(3.dp)).background(accent))
            }
        }

        if (phase == VoicePhase.LISTENING) {
            Surface(
                onClick = onStop,
                shape = RoundedCornerShape(12.dp),
                color = RoseStop.copy(alpha = 0.2f),
                border = BorderStroke(1.2.dp, RoseStop)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Stop listening", tint = RoseStop, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stop", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) CyanGlow else GlassTileBg)
            .border(1.2.dp, if (active) CyanGlow else SubtleBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (active) Color(0xFF061018) else CyanGlow, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = if (active) Color(0xFF061018) else TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HingeSweetSpotGuideOverlay(
    hinge: HingeState,
    showDrawer: Boolean
) {
    val haptic = LocalHapticFeedback.current
    val inSweetSpot = hinge.isInHoloSweetSpot
    val proximity = hinge.sweetSpotProximity
    val isFolding = hinge.angleDegrees < 176f

    var guideVisible by remember { mutableStateOf(false) }
    var lastAngle by remember { mutableStateOf(hinge.angleDegrees) }
    var wasInSweetSpot by remember { mutableStateOf(false) }
    var lockPulseKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(hinge.angleDegrees, inSweetSpot) {
        val moved = abs(hinge.angleDegrees - lastAngle) > 0.8f
        val enteredSweetSpot = inSweetSpot && !wasInSweetSpot
        lastAngle = hinge.angleDegrees
        wasInSweetSpot = inSweetSpot

        if (enteredSweetSpot) {
            lockPulseKey++
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        if (moved || enteredSweetSpot) {
            if (isFolding || enteredSweetSpot) {
                guideVisible = true
                delay(if (inSweetSpot) 1750L else 1050L)
                guideVisible = false
            } else {
                guideVisible = false
            }
        }
    }

    val overlayAlpha by animateFloatAsState(
        targetValue = if (guideVisible && isFolding) 1f else 0f,
        animationSpec = tween(durationMillis = if (guideVisible) 240 else 650),
        label = "hinge_guide_alpha"
    )
    val smoothProximity by animateFloatAsState(
        targetValue = proximity,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "hinge_smooth_prox"
    )
    val lockWave = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(lockPulseKey) {
        if (lockPulseKey > 0) {
            lockWave.snapTo(0f)
            lockWave.animateTo(1f, animationSpec = tween(durationMillis = 880))
        }
    }

    if (overlayAlpha <= 0.01f) return

    val infinite = rememberInfiniteTransition(label = "low_gray_shimmer")
    val breathe by infinite.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "low_gray_breathe"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val hingeY = h * hinge.splitRatio
            val a = overlayAlpha

            val washAlpha = (0.04f + 0.16f * smoothProximity) * a
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1A2029).copy(alpha = washAlpha * 0.55f),
                        Color(0xFF2C3440).copy(alpha = washAlpha),
                        Color(0xFF1A2029).copy(alpha = washAlpha * 0.55f)
                    )
                )
            )

            val travel = 1f - smoothProximity
            val ribbonHalfH = (h * (0.055f + 0.035f * (1f - travel))).coerceAtLeast(24f)
            val topRibbonY = hingeY - travel * (hingeY * 0.88f)
            val botRibbonY = hingeY + travel * ((h - hingeY) * 0.88f)
            val ribbonColor = if (inSweetSpot) Color(0xFFCBD5E1) else Color(0xFF64748B)
            val ribbonPeakAlpha = (if (inSweetSpot) 0.34f * breathe else (0.14f + 0.16f * smoothProximity)) * a

            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        ribbonColor.copy(alpha = ribbonPeakAlpha),
                        Color.Transparent
                    ),
                    startY = topRibbonY - ribbonHalfH,
                    endY = topRibbonY + ribbonHalfH
                ),
                topLeft = Offset(0f, topRibbonY - ribbonHalfH),
                size = Size(w, ribbonHalfH * 2f)
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        ribbonColor.copy(alpha = ribbonPeakAlpha),
                        Color.Transparent
                    ),
                    startY = botRibbonY - ribbonHalfH,
                    endY = botRibbonY + ribbonHalfH
                ),
                topLeft = Offset(0f, botRibbonY - ribbonHalfH),
                size = Size(w, ribbonHalfH * 2f)
            )

            val seamAlpha = (if (inSweetSpot) 0.65f * breathe else 0.18f + 0.28f * smoothProximity) * a
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFF94A3B8).copy(alpha = seamAlpha),
                        Color(0xFFE2E8F0).copy(alpha = seamAlpha),
                        Color(0xFF94A3B8).copy(alpha = seamAlpha),
                        Color.Transparent
                    )
                ),
                start = Offset(w * 0.06f, hingeY),
                end = Offset(w * 0.94f, hingeY),
                strokeWidth = if (inSweetSpot) 3.5f else 2f
            )

            val wave = lockWave.value
            if (wave < 0.99f) {
                val waveAlpha = (1f - wave) * 0.42f * a
                val spread = wave * (h * 0.46f)
                drawLine(
                    color = Color(0xFFCBD5E1).copy(alpha = waveAlpha),
                    start = Offset(w * 0.04f, (hingeY - spread).coerceAtLeast(0f)),
                    end = Offset(w * 0.96f, (hingeY - spread).coerceAtLeast(0f)),
                    strokeWidth = 4f * (1f - wave) + 1f
                )
                drawLine(
                    color = Color(0xFFCBD5E1).copy(alpha = waveAlpha),
                    start = Offset(w * 0.04f, (hingeY + spread).coerceAtMost(h)),
                    end = Offset(w * 0.96f, (hingeY + spread).coerceAtMost(h)),
                    strokeWidth = 4f * (1f - wave) + 1f
                )
            }

            val frameAlpha = (if (inSweetSpot) 0.42f * breathe else 0.14f * smoothProximity) * a
            if (frameAlpha > 0.01f) {
                val pad = 10f
                drawRoundRect(
                    color = Color(0xFF94A3B8).copy(alpha = frameAlpha),
                    topLeft = Offset(pad, pad),
                    size = Size(w - pad * 2f, h - pad * 2f),
                    cornerRadius = CornerRadius(38f, 38f),
                    style = Stroke(width = if (inSweetSpot) 3.5f else 2f)
                )
            }
        }

        if (!showDrawer) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF14181F).copy(alpha = 0.88f * overlayAlpha))
                    .border(
                        width = 1.2.dp,
                        color = (if (inSweetSpot) Color(0xFFE2E8F0) else Color(0xFF94A3B8)).copy(alpha = 0.78f * overlayAlpha),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Text(
                    text = if (inSweetSpot) {
                        "3D HOLO SWEET SPOT • ${hinge.angleDegrees.toInt()}°"
                    } else {
                        "FOLD TO 3D SWEET SPOT • ${hinge.angleDegrees.toInt()}° → 115°"
                    },
                    color = (if (inSweetSpot) TextPrimary else TextSecondary).copy(alpha = overlayAlpha),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
                Box(
                    modifier = Modifier
                        .width(150.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF334155).copy(alpha = 0.75f * overlayAlpha))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(smoothProximity.coerceIn(0.06f, 1f))
                            .clip(RoundedCornerShape(2.dp))
                            .background((if (inSweetSpot) TextPrimary else TextSecondary).copy(alpha = overlayAlpha))
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(GlassTileBg)
            .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF061018),
                checkedTrackColor = CyanGlow,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = GlassCardBg,
                uncheckedBorderColor = GlassBorder
            )
        )
    }
}
