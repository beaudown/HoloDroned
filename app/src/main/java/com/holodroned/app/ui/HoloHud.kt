package com.holodroned.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.holodroned.app.audio.AiBackend
import com.holodroned.app.audio.VoiceSource
import com.holodroned.app.core.DanceStyle
import com.holodroned.app.core.TrackingPreset
import com.holodroned.app.core.TrackingSource
import com.holodroned.app.fold.HingeState
import com.holodroned.app.render.CastMember
import com.holodroned.app.render.StageMode
import com.holodroned.app.render.TravelDirection

enum class HudTab(val label: String) {
    MODES("Modes"),
    MODELS("Models & Cast"),
    STAGE("Stage & Play"),
    VOICE("Voice & AI"),
    HINGE("Hinge & Tracking")
}

/**
 * 5-Tab Dark-Mode Foldable HUD.
 * Lives in the upper half so Real-Object lower-half touch lockout never blocks controls.
 */
@Composable
fun HoloHud(
    hinge: HingeState,
    activeMode: StageMode,
    activeCast: CastMember,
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
    onToggleDuet: (Boolean) -> Unit,
    onToggleTurntable: (Boolean) -> Unit,
    onToggleNightLight: (Boolean) -> Unit,
    onToggleLowerLockout: (Boolean) -> Unit,
    onToggleFocus: (Boolean) -> Unit,
    onSelectDance: (DanceStyle) -> Unit,
    onSpawnLantern: () -> Unit,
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
    var wsUrl by remember { mutableStateOf("ws://100.80.216.88:8765") }

    Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        if (showSeamGuide) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .align(Alignment.Center)
                    .background(Color(0xFF00F0FF))
            )
        }

        // Floating upper-half dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "HOLODRONED • ${hinge.angleDegrees.toInt()}° • ${activeMode.label}",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(Color(0xD90D1117), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onPushToTalk,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isListening) Color(0xFFDA3633) else Color(0xFF238636)
                    )
                ) {
                    Text(if (isListening) "Listening..." else "Talk", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { showDrawer = !showDrawer },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F6FEB))
                ) {
                    Text(if (showDrawer) "Close" else "Menu", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (lastReply.isNotBlank() && !showDrawer) {
            Text(
                text = lastReply,
                color = Color.White,
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 66.dp, start = 20.dp, end = 20.dp)
                    .background(Color(0xCC0D1117), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }

        if (showDrawer) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 66.dp, start = 14.dp, end = 14.dp)
                    .background(Color(0xEE0D1117), RoundedCornerShape(16.dp))
                    .padding(14.dp)
                    .align(Alignment.TopCenter)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ScrollableTabRow(selectedTabIndex = selectedTab, containerColor = Color.Transparent, edgePadding = 0.dp) {
                    HudTab.entries.forEachIndexed { i, tab ->
                        Tab(
                            selected = selectedTab == i,
                            onClick = { selectedTab = i },
                            text = { Text(tab.label, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                        )
                    }
                }

                when (HudTab.entries[selectedTab]) {
                    HudTab.MODES -> {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StageMode.entries.forEach { m ->
                                FilterChip(selected = m == activeMode, onClick = { onSelectMode(m) }, label = { Text(m.label) })
                            }
                        }
                        ToggleRow("25-Min Focus Mode (Nap/Wake)", focusRunning, onToggleFocus)
                        ToggleRow("Night Light (Warm Dim Room)", nightLightEnabled, onToggleNightLight)
                        ToggleRow("Lower-Half Touch Lockout (Real Objects)", lowerLockout, onToggleLowerLockout)
                    }

                    HudTab.MODELS -> {
                        Text("Built-In Procedural Cast", color = Color(0xFF8B949E), fontSize = 12.sp)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CastMember.entries.forEach { c ->
                                FilterChip(selected = c == activeCast, onClick = { onSelectCast(c) }, label = { Text(c.displayName) })
                            }
                        }
                        ToggleRow("Duet Mode (2 Characters)", duetEnabled, onToggleDuet)
                        ToggleRow("Turntable Spin", turntableEnabled, onToggleTurntable)
                        Button(onClick = onPickGlb) { Text("Import Custom .GLB / .glTF / .VRM") }
                    }

                    HudTab.STAGE -> {
                        Text("Dance Style", color = Color(0xFF8B949E), fontSize = 12.sp)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DanceStyle.entries.forEach { d ->
                                FilterChip(selected = d == danceStyle, onClick = { onSelectDance(d) }, label = { Text(d.label) })
                            }
                        }
                        Button(onClick = onSpawnLantern) { Text("Release Glowing Lantern") }
                        Text("Real-Object Road Speed: ${speedKmh.toInt()} km/h", color = Color.White, fontSize = 12.sp)
                        Slider(value = speedKmh, onValueChange = onSpeedChange, valueRange = 0f..200f)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TravelDirection.entries.forEach { dir ->
                                FilterChip(selected = dir == direction, onClick = { onDirectionChange(dir) }, label = { Text(dir.label) })
                            }
                        }
                        Text("Rain / Snow Intensity: ${(weather * 100).toInt()}%", color = Color.White, fontSize = 12.sp)
                        Slider(value = weather, onValueChange = onWeatherChange, valueRange = 0f..1f)
                        ToggleRow("Headlights (Dark Scenes)", headlights, onToggleHeadlights)
                    }

                    HudTab.VOICE -> {
                        Text("Voice Source", color = Color(0xFF8B949E), fontSize = 12.sp)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VoiceSource.entries.forEach { vs ->
                                FilterChip(selected = vs == voiceSource, onClick = { onSelectVoiceSource(vs) }, label = { Text(vs.label) })
                            }
                        }
                        Text("MacBook AI Backend", color = Color(0xFF8B949E), fontSize = 12.sp)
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
                        Button(onClick = { showSeamGuide = !showSeamGuide }) {
                            Text(if (showSeamGuide) "Hide Neon Seam Line" else "Show Neon Seam Line")
                        }
                        Text("Hinge Simulator (${hinge.simulatedAngle?.toInt()?.toString() ?: "Live Sensor"})", color = Color.White, fontSize = 12.sp)
                        Slider(value = hinge.angleDegrees, onValueChange = { onSimAngleChange(it) }, valueRange = 85f..180f)
                        Text("Tracking Source & Preset", color = Color(0xFF8B949E), fontSize = 12.sp)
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

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 13.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
