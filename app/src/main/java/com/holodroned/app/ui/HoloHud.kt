package com.holodroned.app.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DevicesFold
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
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
import com.holodroned.app.audio.VoiceSource
import com.holodroned.app.core.DanceStyle
import com.holodroned.app.core.TrackingPreset
import com.holodroned.app.core.TrackingSource
import com.holodroned.app.fold.HingeState
import com.holodroned.app.render.CastMember
import com.holodroned.app.render.GraphicsQuality
import com.holodroned.app.render.StageMode
import com.holodroned.app.render.TravelDirection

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
private val MutedText = Color(0xFF94A3B8)

/**
 * Streamlined Glassmorphic Foldable HUD.
 * Features an always-ready quick action rail above the hinge plus an animated
 * segmented drawer with 2-column visual cards and live graphics quality/FPS controls.
 */
@Composable
fun HoloHud(
    hinge: HingeState,
    activeMode: StageMode,
    activeCast: CastMember,
    graphicsQuality: GraphicsQuality,
    liveFps: Int,
    savedWsUrl: String,
    duetEnabled: Boolean,
    turntableEnabled: Boolean,
    nightLightEnabled: Boolean,
    lowerLockout: Boolean,
    focusRunning: Boolean,
    danceStyle: DanceStyle,
    speedKmh: Float,
    direction: TravelDirection,
    weather: Float,
    headlights: Boolean,
    voiceSource: VoiceSource,
    aiBackend: AiBackend,
    isListening: Boolean,
    mcpConnected: Boolean,
    lastReply: String,
    trackingPreset: TrackingPreset,
    trackingSource: TrackingSource,
    onSelectMode: (StageMode) -> Unit,
    onSelectCast: (CastMember) -> Unit,
    onSelectQuality: (GraphicsQuality) -> Unit,
    onToggleDuet: (Boolean) -> Unit,
    onToggleTurntable: (Boolean) -> Unit,
    onToggleNightLight: (Boolean) -> Unit,
    onToggleLowerLockout: (Boolean) -> Unit,
    onToggleFocus: (Boolean) -> Unit,
    onSelectDance: (DanceStyle) -> Unit,
    onSpawnLantern: () -> Unit,
    onWave: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onDirectionChange: (TravelDirection) -> Unit,
    onWeatherChange: (Float) -> Unit,
    onToggleHeadlights: (Boolean) -> Unit,
    onPickGlb: () -> Unit,
    onSelectVoiceSource: (VoiceSource) -> Unit,
    onSelectAiBackend: (AiBackend) -> Unit,
    onPushToTalk: () -> Unit,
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

        // Tap-outside backdrop to dismiss drawer cleanly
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
                    .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                    .clickable { selectedTab = 2; showDrawer = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (mcpConnected) Color(0xFF22C55E) else Color(0xFFF59E0B))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "HOLODRONED • ${hinge.angleDegrees.toInt()}° • ${liveFps} FPS • ${activeMode.label}",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onPushToTalk,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isListening) Color(0xFFEF4444) else Color(0xFF16A34A)
                    )
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (isListening) "Listening" else "Talk", fontWeight = FontWeight.Bold, fontSize = 13.sp)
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

        // Live assistant reply bubble
        if (lastReply.isNotBlank() && !showDrawer) {
            Text(
                text = lastReply,
                color = Color.White,
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 60.dp, start = 20.dp, end = 20.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(GlassBg)
                    .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }

        // Always-visible Quick Action Rail (sits neatly above the hinge crease in the upper half)
        AnimatedVisibility(
            visible = !showDrawer,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 26.dp, start = 14.dp, end = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(GlassBg)
                    .border(1.dp, GlassBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                IconButton(
                    onClick = { onSelectCast(castList[(castIdx - 1 + castList.size) % castList.size]) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous cast", tint = Color.White)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedTab = 0; showDrawer = true }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(activeCast.accentRgb[0], activeCast.accentRgb[1], activeCast.accentRgb[2]))
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = activeCast.displayName.substringBefore(" ("),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = { onSelectCast(castList[(castIdx + 1) % castList.size]) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next cast", tint = Color.White)
                }

                QuickPillButton(
                    icon = Icons.Rounded.WavingHand,
                    label = "Wave",
                    active = false,
                    onClick = onWave
                )
                QuickPillButton(
                    icon = Icons.Rounded.MusicNote,
                    label = if (danceStyle == DanceStyle.NONE) "Dance" else danceStyle.label,
                    active = danceStyle != DanceStyle.NONE,
                    onClick = {
                        onSelectDance(
                            if (danceStyle == DanceStyle.NONE) activeCast.defaultDance else DanceStyle.NONE
                        )
                    }
                )
                QuickPillButton(
                    icon = Icons.Rounded.Lightbulb,
                    label = "Lantern",
                    active = false,
                    onClick = onSpawnLantern
                )
            }
        }

        // Animated Glassmorphic Slide-Down Menu Drawer (stays inside upper half for Fold 8 ergonomics)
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Full-width Segmented Pill Navigation Bar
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

                // Scrollable tab content area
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
                                    onClick = onSpawnLantern,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Release Lantern")
                                }
                                Button(
                                    onClick = onWave,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7490)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.WavingHand, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Wave Hello")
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
                            ToggleRow("25-Min Focus Mode (Nap / Wake)", focusRunning, onToggleFocus)
                            ToggleRow("Lower-Half Touch Lockout", lowerLockout, onToggleLowerLockout)
                        }

                        HudTab.VOICE -> {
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
                        }

                        HudTab.HINGE -> {
                            Text("50% Hinge Split Calibration: ${"%.1f".format(hinge.splitRatio * 100f)}%", color = Color.White, fontSize = 12.sp)
                            Slider(value = hinge.calibrationOffset, onValueChange = onCalibrationChange, valueRange = -0.02f..0.02f)
                            Button(onClick = { showSeamGuide = !showSeamGuide }, shape = RoundedCornerShape(12.dp)) {
                                Text(if (showSeamGuide) "Hide Neon Seam Line" else "Show Neon Seam Line")
                            }
                            Text("Hinge Simulator (${hinge.simulatedAngle?.toInt()?.toString() ?: "Live Sensor"})", color = Color.White, fontSize = 12.sp)
                            Slider(value = hinge.angleDegrees, onValueChange = { onSimAngleChange(it) }, valueRange = 85f..180f)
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
            .border(
                1.dp,
                if (active) CyanGlow else Color(0x28FFFFFF),
                RoundedCornerShape(12.dp)
            )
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
