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

private val GlassStripBg = Color(0xC2060A11)
private val GlassDrawerBg = Color(0xF2070B13)
private val GlassCardBg = Color(0xFF0E1523)
private val GlassSubBg = Color(0xFF080D17)
private val GlassBorder = Color(0x3860A5FA)
private val SubtleBorder = Color(0x1EFFFFFF)
private val CyanGlow = Color(0xFF22D3EE)
private val ListenEmerald = Color(0xFF10F5B8)
private val ThinkViolet = Color(0xFFA855F7)
private val AmberWarn = Color(0xFFF59E0B)
private val MutedText = Color(0xFF94A3B8)

/**
 * HoloDroned v9.0 Streamlined 3D-Pure Foldable HUD:
 * - Bottom half (y > 50%) and hinge crease remain 100% free of 2D UI overlays.
 * - Ultra-slim stealth-hideable top strip with smart Tailscale/LAN auto-connect pill.
 * - Clean 4-tab menu (Cast, Stage, Live, System) with collapsible advanced sections.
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
        targetValue = if (isFlatNormal) 0.78f else 0.46f,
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

        // Ultra-slim floating top strip
        AnimatedVisibility(
            visible = !hudHidden,
            enter = fadeIn(tween(220)) + slideInVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy)
            ) { -it },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(220)) { -it },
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
                // Clickable Smart Auto-Connect Pill (shows Tailscale / LAN route when linked)
                val connColor = when {
                    voicePhase == VoicePhase.LISTENING -> ListenEmerald
                    voicePhase == VoicePhase.THINKING -> ThinkViolet
                    mcpConnected -> Color(0xFF22C55E)
                    mcpProbing -> CyanGlow
                    else -> AmberWarn
                }
                val connLabel = when {
                    mcpConnected && mcpRouteLabel == "Tailscale" -> "Mac • TS"
                    mcpConnected && mcpRouteLabel == "LAN" -> "Mac • LAN"
                    mcpConnected -> "Mac"
                    mcpProbing -> "Linking…"
                    else -> "Connect"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (mcpConnected) Color(0x2622C55E) else if (mcpProbing) Color(0x2422D3EE) else Color(0x24F59E0B))
                        .border(1.dp, connColor.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                        .clickable { onQuickConnectToggle() }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(connColor))
                    Text(connLabel, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                // Reactive Posture Pill (Normal Flat vs 3D Holo Fold)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isFlatNormal) Color(0x2238BDF8) else Color(0x24A855F7))
                        .border(
                            1.dp,
                            if (isFlatNormal) CyanGlow.copy(alpha = 0.5f) else ThinkViolet.copy(alpha = 0.65f),
                            RoundedCornerShape(16.dp)
                        )
                        .clickable { onSimAngleChange(if (isFlatNormal) 115f else 180f) }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (isFlatNormal) "Normal" else "3D Holo",
                        color = if (isFlatNormal) CyanGlow else Color(0xFFD8B4FE),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                // 1-Tap Camera Re-Center (hardware-gimbal style snap to center)
                StripIconButton(
                    icon = Icons.Rounded.MyLocation,
                    contentDescription = "Recenter Camera",
                    active = false,
                    activeColor = CyanGlow,
                    onClick = onRecenterView
                )

                StripIconButton(
                    icon = Icons.Rounded.DarkMode,
                    contentDescription = "Pure Black Mode",
                    active = isPureBlack,
                    activeColor = CyanGlow,
                    onClick = { onTogglePureBlack(!isPureBlack) }
                )

                StripIconButton(
                    icon = if (fullScreenEnabled) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = "Full Screen",
                    active = fullScreenEnabled,
                    activeColor = CyanGlow,
                    onClick = { onToggleFullScreen(!fullScreenEnabled) }
                )

                // Compact Mic Pill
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

                // Compact Menu Pill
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
                    Text(if (showDrawer) "Close" else "Menu", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    if (updateInfo.isNewer && !showDrawer) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(ListenEmerald))
                    }
                }

                StripIconButton(
                    icon = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Hide HUD",
                    active = false,
                    activeColor = MutedText,
                    onClick = { showDrawer = false; hudHidden = true }
                )
            }
        }

        // Top-edge transient feedback stack (never crosses hinge)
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

            AnimatedVisibility(visible = actionFeedback != null, enter = fadeIn(), exit = fadeOut()) {
                actionFeedback?.let { fb ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xE0071A14))
                            .border(1.dp, if (fb.ok) ListenEmerald else AmberWarn, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (fb.ok) ListenEmerald else AmberWarn,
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

        // Clean 4-Tab Glassmorphic Drawer (strictly upper half above hinge)
        AnimatedVisibility(
            visible = showDrawer && !hudHidden,
            enter = fadeIn(tween(190)) + slideInVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy)
            ) { -it / 4 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(170)) { -it / 4 },
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(drawerHeightFraction)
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
                // Clean 4-Tab Segmented Navigation
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(GlassSubBg)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                tab.icon,
                                contentDescription = tab.label,
                                tint = if (selected) CyanGlow else MutedText,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = tab.label,
                                color = if (selected) Color.White else MutedText,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                            if (tab == HudTab.SYSTEM && updateInfo.isNewer) {
                                Spacer(Modifier.width(4.dp))
                                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(ListenEmerald))
                            }
                        }
                    }
                }

                // Tab Body
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (HudTab.entries[selectedTab]) {
                        HudTab.CAST -> {
                            // Compact Active Character Strip + Quick Wave/Dance
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(GlassCardBg)
                                    .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onSelectCast(castList[(castIdx - 1 + castList.size) % castList.size]) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Prev", tint = Color.White)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(activeCast.accentRgb[0], activeCast.accentRgb[1], activeCast.accentRgb[2]))
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(activeCast.displayName, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    IconButton(
                                        onClick = { onSelectCast(castList[(castIdx + 1) % castList.size]) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Next", tint = Color.White)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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

                            // 3-Column Cast Picker (12 models including 4 NEW!)
                            SectionCard("Companions (${castList.size})") {
                                castList.chunked(3).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        rowItems.forEach { member ->
                                            val isSelected = member == activeCast
                                            Surface(
                                                onClick = { onSelectCast(member) },
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (isSelected) Color(0xFF172B47) else GlassSubBg,
                                                border = BorderStroke(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
                                                    color = if (isSelected) CyanGlow else SubtleBorder
                                                ),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(member.bodyRgb[0], member.bodyRgb[1], member.bodyRgb[2]))
                                                            .border(
                                                                2.dp,
                                                                Color(member.accentRgb[0], member.accentRgb[1], member.accentRgb[2]),
                                                                CircleShape
                                                            )
                                                    )
                                                    Spacer(Modifier.width(7.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                            Text(
                                                                text = member.displayName.substringBefore(" ("),
                                                                color = Color.White,
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 11.sp,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            if (member.isNew) {
                                                                Text("NEW", color = ListenEmerald, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
                                                            }
                                                        }
                                                        Text(
                                                            text = member.displayName.substringAfter("(", "").removeSuffix(")"),
                                                            color = MutedText,
                                                            fontSize = 9.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }

                            // Style, Skin & Motion in one tidy card
                            SectionCard("Silhouette, Skin & Movement") {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    BodyStyle.entries.forEach { style ->
                                        SegmentedChoice(style.label, style == bodyStyle, { onSelectBodyStyle(style) }, Modifier.weight(1f))
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SkinStyle.entries.forEach { skin ->
                                        SegmentedChoice(skin.label, skin == skinStyle, { onSelectSkinStyle(skin) }, Modifier.weight(1f))
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MotionStyle.entries.forEach { ms ->
                                        SegmentedChoice(
                                            if (ms == MotionStyle.NATURAL) "Natural (Organic)" else "Robot (Bobble)",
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
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        modelClips.forEach { clip ->
                                            FilterChip(selected = false, onClick = { onPlayClip(clip) }, label = { Text(clip, fontSize = 11.sp) })
                                        }
                                    }
                                }
                            }
                        }

                        HudTab.STAGE -> {
                            SectionCard("Look & Performance") {
                                ToggleRow("Pure OLED Black Void", isPureBlack, onTogglePureBlack)
                                ToggleRow("Battery Saver (Adaptive FPS)", batterySaverEnabled, onToggleBatterySaver)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StageTheme.entries.forEach { th ->
                                        FilterChip(selected = th == stageTheme, onClick = { onSelectTheme(th) }, label = { Text(th.label, fontSize = 11.sp) })
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    GraphicsQuality.entries.forEach { q ->
                                        SegmentedChoice(q.label, q == graphicsQuality, { onSelectQuality(q) }, Modifier.weight(1f))
                                    }
                                }
                            }

                            SectionCard("Express & Play") {
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Emotion.entries.forEach { emo ->
                                        FilterChip(
                                            selected = false,
                                            onClick = { onSelectEmotion(emo) },
                                            label = { Text(emo.name.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 11.sp) }
                                        )
                                    }
                                }
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    DanceStyle.entries.forEach { d ->
                                        FilterChip(selected = d == danceStyle, onClick = { onSelectDance(d) }, label = { Text(d.label, fontSize = 11.sp) })
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(
                                        onClick = onTossOrb,
                                        shape = RoundedCornerShape(11.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7490)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.SportsBaseball, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Orb", fontSize = 11.sp)
                                    }
                                    Button(onClick = onSpawnLantern, shape = RoundedCornerShape(11.dp), modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.Lightbulb, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Lantern", fontSize = 11.sp)
                                    }
                                    Button(
                                        onClick = onRollDie,
                                        shape = RoundedCornerShape(11.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB45309)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Roll d6", fontSize = 11.sp)
                                    }
                                }
                            }

                            // Collapsible Atmosphere & Road Effects (keeps Stage clean)
                            CollapsibleSection("Atmosphere, Audio & Road Effects", showAtmosphere, { showAtmosphere = !showAtmosphere }) {
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AmbientSound.entries.forEach { amb ->
                                        FilterChip(selected = amb == ambientSound, onClick = { onSelectAmbient(amb) }, label = { Text(amb.label, fontSize = 11.sp) })
                                    }
                                }
                                ToggleRow("Night Light (Warm Dim)", nightLightEnabled, onToggleNightLight)
                                Text("Road Speed: ${speedKmh.toInt()} km/h", color = Color.White, fontSize = 11.sp)
                                Slider(value = speedKmh, onValueChange = onSpeedChange, valueRange = 0f..200f)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TravelDirection.entries.forEach { dir ->
                                        FilterChip(selected = dir == direction, onClick = { onDirectionChange(dir) }, label = { Text(dir.label, fontSize = 11.sp) })
                                    }
                                }
                                Text("Rain / Snow: ${(weather * 100).toInt()}%", color = Color.White, fontSize = 11.sp)
                                Slider(value = weather, onValueChange = onWeatherChange, valueRange = 0f..1f)
                                ToggleRow("Headlights", headlights, onToggleHeadlights)
                            }
                        }

                        HudTab.LIVE -> {
                            // Smart Auto-Connect Status Card (Tailscale + LAN failover)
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
                                                mcpProbing -> "Probing Tailscale & Local LAN…"
                                                else -> "Offline — tap Auto-Connect"
                                            },
                                            color = if (mcpConnected) ListenEmerald else if (mcpProbing) CyanGlow else AmberWarn,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = activeWsUrl.ifBlank { savedWsUrl },
                                            color = MutedText,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Button(
                                        onClick = { if (mcpConnected) onDisconnectMcp() else onQuickConnectToggle() },
                                        shape = RoundedCornerShape(11.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (mcpConnected) Color(0xFF334155) else Color(0xFF059669)
                                        )
                                    ) {
                                        Text(if (mcpConnected) "Disconnect" else "Auto-Connect", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                ToggleRow("Hands-Free Continuous Voice", handsFreeEnabled, onToggleHandsFree)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    VoiceSource.entries.forEach { vs ->
                                        FilterChip(selected = vs == voiceSource, onClick = { onSelectVoiceSource(vs) }, label = { Text(vs.label, fontSize = 11.sp) })
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AiBackend.entries.forEach { b ->
                                        FilterChip(selected = b == aiBackend, onClick = { onSelectAiBackend(b) }, label = { Text(b.label, fontSize = 11.sp) })
                                    }
                                }
                            }

                            // Desk Clock, Focus & Live Mac Controls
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
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(value = wsUrl, onValueChange = { wsUrl = it }, singleLine = true, modifier = Modifier.weight(1f))
                                    Button(onClick = { onConnectMcp(wsUrl) }) {
                                        Text("Save", fontSize = 11.sp)
                                    }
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
                                    Text("Installed: $installedVersionLabel", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    if (updateInfo.isNewer) {
                                        Text("NEW v${updateInfo.versionName}", color = ListenEmerald, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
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
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = onCheckUpdate,
                                        enabled = !updateBusy,
                                        shape = RoundedCornerShape(11.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Check", fontSize = 11.sp)
                                    }
                                    Button(
                                        onClick = onInstallUpdate,
                                        enabled = updateInfo.available && !updateBusy,
                                        shape = RoundedCornerShape(11.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (updateInfo.isNewer) Color(0xFF059669) else Color(0xFF0E7490)
                                        ),
                                        modifier = Modifier.weight(1.4f)
                                    ) {
                                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (updateInfo.isNewer) "Update APK" else "Install Staged", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            SectionCard("Display & Telemetry (${if (isFlatNormal) "Normal" else "3D Holo"} • ${hinge.angleDegrees.toInt()}° • ${liveFps} FPS)") {
                                ToggleRow("True Full-Screen Immersive Mode", fullScreenEnabled, onToggleFullScreen)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = onRecenterView,
                                        shape = RoundedCornerShape(11.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Recenter Cam", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                    Button(
                                        onClick = onSendScreenReport,
                                        shape = RoundedCornerShape(11.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7490)),
                                        modifier = Modifier.weight(1.2f)
                                    ) {
                                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Report to Mac", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                }
                                Text(
                                    text = calibrationStatus,
                                    color = if (calibrationStatus.startsWith("Saved") || calibrationStatus.startsWith("Calibrated")) ListenEmerald else if (calibrationStatus.startsWith("Offline")) AmberWarn else MutedText,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            CollapsibleSection("Advanced Hinge & Eye Tracking", showAdvancedHinge, { showAdvancedHinge = !showAdvancedHinge }) {
                                Text("50% Hinge Split: ${"%.1f".format(hinge.splitRatio * 100f)}%", color = Color.White, fontSize = 11.sp)
                                Slider(value = hinge.calibrationOffset, onValueChange = onCalibrationChange, valueRange = -0.02f..0.02f)
                                Button(onClick = { showSeamGuide = !showSeamGuide }, shape = RoundedCornerShape(11.dp)) {
                                    Text(if (showSeamGuide) "Hide Neon Seam Line" else "Show Neon Seam Line", fontSize = 11.sp)
                                }
                                Text("Hinge Simulator (${hinge.simulatedAngle?.toInt()?.toString() ?: "Live Sensor"})", color = Color.White, fontSize = 11.sp)
                                Slider(value = hinge.angleDegrees, onValueChange = { onSimAngleChange(it) }, valueRange = 85f..180f)
                                if (hinge.simulatedAngle != null) {
                                    Button(onClick = { onSimAngleChange(null) }, shape = RoundedCornerShape(11.dp)) {
                                        Text("Reset to Live Hinge Sensor", fontSize = 11.sp)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TrackingSource.entries.forEach { src ->
                                        FilterChip(selected = src == trackingSource, onClick = { onSelectTrackingSource(src) }, label = { Text(src.label, fontSize = 11.sp) })
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TrackingPreset.entries.forEach { p ->
                                        FilterChip(selected = p == trackingPreset, onClick = { onSelectPreset(p) }, label = { Text(p.label, fontSize = 11.sp) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Reactive Flat-Mode Bottom Companion Dock (auto-hides when folded into 3D Holo Stage)
        AnimatedVisibility(
            visible = isFlatNormal && !showDrawer && !hudHidden,
            enter = fadeIn(tween(240)) + slideInVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy)
            ) { it / 2 },
            exit = fadeOut(tween(170)) + slideOutVertically(tween(200)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp, start = 14.dp, end = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(GlassStripBg)
                    .border(1.dp, GlassBorder, RoundedCornerShape(22.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (mcpConnected) ListenEmerald else AmberWarn)
                        )
                        Text(
                            text = activeCast.displayName.substringBefore(" ("),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (mcpConnected) "• $mcpRouteLabel" else "• Offline",
                            color = if (mcpConnected) ListenEmerald else MutedText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = if (mcpConnected && macTelemetry.batteryPct >= 0) {
                            "Mac ${macTelemetry.batteryPct}% • ${macTelemetry.frontApp} • Vol ${if (macTelemetry.muted) "Mute" else "${macTelemetry.volumePct}%"}"
                        } else if (mcpConnected) {
                            "MacBook Linked • Drag to orbit, tap to interact"
                        } else {
                            "Normal View • Fold screen to enter 3D Holo Stage"
                        },
                        color = MutedText,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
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
                        contentDescription = "Recenter Camera",
                        active = false,
                        activeColor = CyanGlow,
                        onClick = onRecenterView
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(15.dp))
                            .background(if (voicePhase == VoicePhase.LISTENING) Color(0xFF059669) else Color(0xFF2563EB))
                            .clickable { if (voicePhase == VoicePhase.LISTENING) onStopListening() else onPushToTalk() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            if (voicePhase == VoicePhase.LISTENING) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = "Talk",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (voicePhase == VoicePhase.LISTENING) "Stop" else "Talk",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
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
            .clip(RoundedCornerShape(16.dp))
            .background(GlassCardBg)
            .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
            .animateContentSize()
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title.uppercase(),
                color = if (expanded) CyanGlow else MutedText,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp
            )
            Icon(
                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = title,
                tint = if (expanded) CyanGlow else MutedText,
                modifier = Modifier.size(18.dp)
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
        shape = RoundedCornerShape(11.dp),
        color = if (active) Color(0xFF172B47) else GlassSubBg,
        border = BorderStroke(1.dp, if (active) CyanGlow else SubtleBorder),
        modifier = modifier
    ) {
        Box(modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = if (active) CyanGlow else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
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
        color = if (selected) Color(0xFF172B47) else GlassSubBg,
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
                .background(GlassSubBg)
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
                Text(headline, color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.0.sp)
            }
            Text(subtitle, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                Box(modifier = Modifier.width(3.dp).height(barDp).clip(RoundedCornerShape(3.dp)).background(accent))
            }
        }

        if (phase == VoicePhase.LISTENING) {
            Surface(
                onClick = onStop,
                shape = RoundedCornerShape(10.dp),
                color = Color(0x33EF4444),
                border = BorderStroke(1.dp, Color(0xAAEF4444))
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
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

    // Wake up smoothly whenever the user folds/unfolds (or moves the Hinge Simulator), then auto-fade once settled.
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

            // 1. Soft OLED-friendly low-gray ambient wash that rises smoothly as you fold toward the sweet spot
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

            // 2. Two converging low-gray light ribbons sweeping from top & bottom edges into the hinge crease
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

            // 3. Subtle low-gray center crease alignment beam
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

            // 4. Attention-grabbing lock-in ripple wave + soft silver-gray perimeter frame inside the 3% sweet spot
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

        // Minimal floating low-gray angle pill (strictly upper half, auto-hides with overlayAlpha)
        if (!showDrawer) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF14181F).copy(alpha = 0.82f * overlayAlpha))
                    .border(
                        width = 1.dp,
                        color = (if (inSweetSpot) Color(0xFFCBD5E1) else Color(0xFF64748B)).copy(alpha = 0.72f * overlayAlpha),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = if (inSweetSpot) {
                        "3D HOLO SWEET SPOT • ${hinge.angleDegrees.toInt()}°"
                    } else {
                        "FOLD TO 3D SWEET SPOT • ${hinge.angleDegrees.toInt()}° → 115°"
                    },
                    color = (if (inSweetSpot) Color(0xFFF1F5F9) else Color(0xFFCBD5E1)).copy(alpha = overlayAlpha),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
                Box(
                    modifier = Modifier
                        .width(136.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF334155).copy(alpha = 0.65f * overlayAlpha))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(smoothProximity.coerceIn(0.06f, 1f))
                            .clip(RoundedCornerShape(2.dp))
                            .background((if (inSweetSpot) Color(0xFFE2E8F0) else Color(0xFF94A3B8)).copy(alpha = overlayAlpha))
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
            .clip(RoundedCornerShape(12.dp))
            .background(GlassSubBg)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
