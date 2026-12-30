# HoloDroned

Unified head-tracked pocket hologram, interactive 3D model stage, physical-object diorama, focus desk companion, and MacBook MCP-driven AI character for the **Samsung Galaxy Z Fold 8** (and flat Android devices).

Built in **Kotlin + Google Filament (`1.82.0`)** with **cloud-only GitHub Actions APK builds** (no Android Studio or local Android SDK required on your Mac).

## Included Feature Modules
1. **Companion & Trapdoor Lantern Well (Tinyfolk):** Kooima off-axis dual-viewport projection split at the calibrated 50% hinge line, `OneEuro3` (half cutoff/beta on Z), 2-viewer tracking, 8 procedural 3D characters + Duet mode, autonomous `Brain` (breathing, blinking, 5 gestures, 5 beat-synced dances), trapdoor well drop with 7 glowing rising lanterns + `VibratorManager` knock haptics, and procedural `AudioTrack` synth/chirps.
2. **Real-Object / Diecast Stage (Duorama):** Moving ground & backdrop (0-200 km/h), 4-way heading, rain/snow intensity, headlights toggle, and strict **lower-half touch lockout** so physical toys/cars on the lower screen never trigger controls.
3. **Desk Pet & Focus Mode (Foldling):** 25-minute Focus Pomodoro timer (character naps while you work, wakes & cheers on break), warm Night Light mode, and swipe-to-shoot wall basketball hoop mini-game.
4. **Custom 3D Model Viewer (ImmersiveView):** Import `.glb`/`.gltf`/`.vrm` files via Android storage picker, play embedded animations, wrap static or rigged models in procedural hop/dance/talk motion, toggle Turntable & PBR/Toon shading, pick `Steady`/`Balanced`/`Responsive` tracking, or use drag-to-orbit fallback.
5. **5-Tab Dark-Mode Foldable HUD & Voice/AI Bridge:** Floating upper-half dock with **Modes**, **Models & Cast**, **Stage & Play**, **Voice & AI**, and **Hinge & Tracking** tabs. Switch seamlessly between **Offline Chirps**, **On-Device Speech**, and **MacBook MCP AI** (supporting both local **LM Studio/Ollama** and **Gemini API**).

## Cloud APK Build (GitHub Actions)
Push to `https://github.com/beaudown/HoloDroned` -> open **Actions** -> download **`HoloDroned-debug-apk`** directly on your Galaxy Z Fold 8 and tap to install.

## MacBook MCP Server
```bash
cd mcp-server
python3 -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
# Optional: set GEMINI_API_KEY=... or LOCAL_LLM_URL=http://localhost:1234/v1
python holodroned_mcp.py
```
