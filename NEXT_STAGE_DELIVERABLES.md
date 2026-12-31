# HoloDroned v7 — Next-Stage Deliverables Roadmap

All v7 features preserve **3D-pure screen separation** (bottom screen `y > 50%` and hinge crease `y ≈ 50%` remain 100% free of 2D UI overlays).

## Stage 1 — MacBook MCP Intelligence & Proactive Companion (`holodroned_mcp.py`)
- [x] Rolling 12-turn conversation memory + automatic `HoloDroned_Notes.md` context injection
- [x] Built-in HTTP `POST /notify` webhook on port `8765` for build/script completion alerts
- [x] Proactive MacBook low-battery (<15%) 3D alert (lantern + gentle spoken nudge)
- [x] One-command **Deep Work** macro (MacBook + Fold 8 Focus/Night Light/Pomodoro)
- [x] Voice routing for 3D Stage Themes, 3D Die Roll / Coin Flip, and Ambient Soundscapes

## Stage 2 — 3D Stage Worlds, Independent Duet AI & 3D Die (`HoloRenderer.kt`)
- [x] 4 live 3D Stage Themes (`Cyber Dock`, `Zen Garden`, `Cozy Lamp`, `Starfield`)
- [x] Independent `partnerBrain` for Duet Mode (separate blinks, glances, and reactions)
- [x] Interactive spinning 3D Holo-Die / Coin Toss physics prop with haptics and result callback

## Stage 3 — Procedural Ambient Soundscapes (`VoiceAudioEngine.kt`)
- [x] Zero-asset procedural ambient audio engine (`Off`, `Soft Rain`, `Warm Hearth`, `Focus Drone`)
- [x] Automatic audio ducking while speaking or listening, clean pause/destroy lifecycle

## Stage 4 — Top-Half Drawer Controls & Remote Protocol (`HoloHud.kt`, `MainActivity.kt`, `RemoteBridge.kt`)
- [x] In-app `.GLB` / `.VRM` animation clip picker chips when a custom model is loaded
- [x] Stage Theme selector, Ambient Sound selector, and 3D Die Roll button in top-half `Menu` drawer
- [x] `RemoteBridge` commands (`set_theme`, `roll_die`, `set_ambient`, `start_focus_macro`) + DataStore persistence
