# HoloDroned — State, Flags, & Decision Log (Multi-Agent Handoff Ledger)

**Purpose:** Single source of truth for **Gemini, ChatGPT, Codex, Hermes, and OpenClaw** so any agent can inspect every active state flag, default, architectural constraint, who changed what, when, and *why* — without guessing or regressing earlier decisions.

- **Repository:** `/Users/z3k3z/Developer/HoloDroned` (GitHub: `github.com/beaudown/HoloDroned`, branch `main`)
- **Live MacBook Hub:** `/Users/z3k3z/Applications/HoloDronedMCP/` (`holodroned_mcp.py`, `SOUL.md`, `updates/`, `audit_log.jsonl`, `last_screen_report.json`)
- **Runtime Audit Stream:** `/Users/z3k3z/Applications/HoloDronedMCP/audit_log.jsonl` (append-only JSONL; also served via `GET /audit-log` on port `8765`)
- **Never Touch:** `/Users/z3k3z/Developer/Fold8-Duo` (separate project); LaunchAgent `com.z3k3z.holodroned.mcp.plist` must keep `RunAtLoad=false` and `KeepAlive=false` (controlled via `ServiceDock Bar.app`).

---

## 1. Current Android App State & Default Flags (`v9.3.0`, `versionCode = 93`)

| State / DataStore Key | Default Value | Allowed Values | Why It Is Set This Way |
|---|---|---|---|
| `KEY_HANDS_FREE` (`handsFreeEnabled`) | **`true`** (changed in v9.2.0) | `true`, `false` | Michael requested Auto-Listen ON by default and effortless 1-tap resume without tapping 2–3 times after TTS finishes. |
| `KEY_SKIN_STYLE` (`skinStyle`) | **`HOLO`** (`"Holo"`) | `HOLO`, `NATURAL`, `ANDROIDY`, `ABSTRACT` | Added in v9.2.0 so every character can switch between holographic studio, realistic natural skin/fabric, kid-friendly glossy clearcoat vinyl ("Androidy"), and chrome/obsidian art sculpture. |
| `KEY_BODY_STYLE` (`bodyStyle`) | **`CHIBI`** | `CHIBI`, `ADULT`, `BOXY` | Preserves slender stylized silhouette by default while supporting tall adult proportions and classic boxy forms. |
| `KEY_MOTION_STYLE` (`motionStyle`) | **`NATURAL`** | `NATURAL`, `ROBOT` | Smooth articulated gait by default with optional classic playful bobble mode. |
| `KEY_THEME` (`stageTheme`) | **`PURE_BLACK`** | `PURE_BLACK`, `CYBER_DOCK`, `ZEN_GARDEN`, `COZY_LAMP`, `STARFIELD` | OLED Pure Black maximizes floating 3D hologram contrast on the Galaxy Z Fold 8. |
| `KEY_PRESENTATION` (`presentation`) | **`FLAT_NORMAL`** when unfolded; **`FOLDED_STAGE`** when folded | `FLAT_NORMAL`, `FOLDED_STAGE` | Unfolded flat launches into clean 2D/perspective companion dock + drawer; folded keeps bottom half (`y > 50%`) and hinge crease 100% free of 2D overlays. |
| `KEY_BATTERY_SAVER` (`batterySaver`) | **`false`** | `true`, `false` | Full frame rate by default; optional adaptive 24–30 FPS pacing for long desk sessions. |
| `KEY_CAST` (`activeActor`) | **`PIM`** | 19 procedural cast + custom `.glb`/`.gltf` | Standing rule: add **1–3 diverse new characters** per iteration (personal device use). v9.3.0 adds `ATLAS` (Astro Mech) and `MOCHI` (Cloud Fox). |
| `KEY_BRIDGE_URL` (`bridgeUrl`) | `ws://100.80.216.88:8765` | Any LAN or Tailscale `ws://host:8765` | Tailscale IP works reliably across Wi-Fi/cellular between Fold 8 and MacBook Pro / Hermes. |
| `KEY_CAL_WIDTH_M` / `KEY_CAL_HEIGHT_M` / `KEY_CAL_EYE_Z_M` | `null` (dynamic `DisplayMetrics` fallback) | Calibrated physical meters | Persists closed-loop overrides pushed from `calibration_profile.json` via `set_calibration_profile` and applies them directly to `HoloRenderer` off-axis frustums. |
| `HOLO_SWEET_SPOT_DEG` / `HOLO_SWEET_SPOT_MARGIN_DEG` | **`115°` ± `5.4°`** (`109.6°–120.4°`) | Exact 3% margin of 180° fold travel | Drives the smooth low-gray converging crease animation + lock-in ripple/haptic cue (`HingeSweetSpotGuideOverlay`) so Michael immediately feels when the Fold 8 hits the optimal 3D holographic angle, then auto-fades to pure OLED black. |

---

## 2. MacBook / Hermes Daemon Config & Safety Flags (`holodroned_mcp.py` v9.3)

| Env / Flag / File | Default | Purpose & Reasoning |
|---|---|---|
| `HOLODRONED_WS_HOST` / `HOLODRONED_WS_PORT` | `0.0.0.0` / `8765` | Single-port zero-dependency RFC 6455 WebSocket + HTTP hub (Tailscale `100.80.216.88`, LAN `192.168.12.244`). |
| `_READ_ONLY_MAC_ACTIONS` | `{"mac_status"}` | Only read-only telemetry runs immediately without asking. |
| `_pending_mac_action` + `_PENDING_ACTION_TTL_SEC` | `None` / `120.0s` | **Server-side Ask-Before-Acting Confirmation Gate.** Every mutating Mac or destructive voice action (`open_app`, `volume`, `media`, `dark_mode`, `quick_note`, `web_search`, `clear_memory`) is staged here until Michael explicitly confirms ("yes" / "go ahead" / "confirm") or cancels ("no" / "cancel"). |
| `AUDIT_LOG_FILE` (`HOLODRONED_AUDIT_LOG`) | `audit_log.jsonl` | Append-only structured JSONL logging every connection, state change, screen report, voice turn, proposed action, confirmation/denial, execution, soul evolution, and OTA download with ISO-8601 timestamp, `actor`, `event`, `approved`, `reason`, and `details`. |
| `SOUL_FILE` (`HOLODRONED_SOUL_FILE`) | `SOUL.md` | Living companion personality & permission rules; injected into every LLM turn. |
| `SCREEN_REPORT_FILE` | `last_screen_report.json` | Stores Fold 8 physical screen/3D calibration payload when Michael taps **System → Report to Mac**. Status as of `2027-01-01T16:48-08:00`: **not yet received** (`has_screen_report: false`). |
| `UPDATES_DIR` | `updates/` | Stages latest signed/debug APK + `latest.json` for 1-tap OTA self-update (`GET /updates/latest`, `GET /updates/download`). |

### Live HTTP & MCP Endpoints
- `ws://host:8765` — Bidirectional Fold 8 state, voice, telemetry, and command bridge
- `GET /health` — Live daemon health, Tailscale/LAN IPs, Fold connection status, pending action, OTA info, and Mac telemetry
- `GET /audit-log` — Last 100 structured JSONL audit records (also available via MCP tool `get_audit_log`)
- `GET /screen-report` & `POST /screen-report` — Read latest + posture-keyed Fold 8 screen calibration reports, or ingest HTTP fallback reports when WebSocket is offline
- `GET /calibration-profile` — Read saved `calibration_profile.json` (also manageable via MCP `get_calibration_profile` / `apply_calibration_profile`)
- `GET /soul` — Current `SOUL.md` content
- `GET /updates/latest` & `GET /updates/download` — In-app OTA update check & APK stream
- `POST /notify` — Proactive webhook notification to Fold 8

---

## 3. Chronological Decision & Evolution Log

### `[2026-12-31]` — **v9.0.0** (`bd7f147` → `f74255d`) — *Actor: Michael + Gemini*
- **What changed:** Built zero-dependency portable Mac/Hermes MCP daemon (`holodroned_mcp.py`), in-app LAN/Tailscale OTA updater (`System` tab), living `SOUL.md`, unfolded `FLAT_NORMAL` presentation mode, and 4 surprise new cast members.
- **Why:** Keep the Fold 8 hologram pure on folded screens while giving an ergonomic unfolded control dock and seamless updates without USB cables.

### `[2027-01-01 15:22 PST]` — **v9.1.0** (`d0100cd`, GH Actions run `#47`) — *Actor: Michael + Gemini*
- **What changed:** Added Social Presence / Triadic Joint Attention engine (`SocialContext`, non-looping stochastic posture holds, deep biological sighs, eye-leads-head ocular saccades, asymmetric brows/lids, proxemics, complementary duet turn-taking), 1-tap **Camera Re-Center** (hardware-gimbal-style camera recenter wording, not "gimbal recenter"), and +2 characters (`Orion` Transformer & `Pika` Spark). Staged `HoloDroned-v9.1.0.apk` in `updates/` and backed up to Google Drive.
- **Why:** Eliminate robotic looping so companions feel genuinely alive and socially aware; clarify Camera Re-Center UX.

### `[2027-01-01 16:48 PST]` — **v9.2.0** (`versionCode = 92`) — *Actor: Michael + Gemini*
- **What changed:**
  1. **PBR Skin Finishes (`SkinStyle`) & Clearcoat Material:** Extended `clay_lit.mat` with Filament `clearCoat` + `clearCoatRoughness`; added 4 selectable finishes (`Holo`, `Natural`, `Androidy`, `Art`) in `StageActor.kt`, `HoloRenderer.kt`, `RemoteBridge.kt`, `HoloHud.kt`, and `holodroned_mcp.py`.
  2. **+3 New Characters (Cast = 17):** Added **`Buddy (Androidy)`**, **`Aura (Kinetic Art)`** (nested gyroscopic rings + crystal core + orbiting satellites), and **`Prism (Origami Art)`** (interlocking diamond monoliths + cantilevered wings).
  3. **Effortless Default-On Auto-Listen (`VoiceAudioEngine.kt` + `MainActivity.kt`):** Set `handsFreeEnabled = true` by default; added `userPausedListening` guard, silent auto-rearm (`fromAutoRearm = true`) that never toggles listening off or chirps, 1-tap TTS interrupt-and-listen, 320ms post-TTS re-arm, and automatic recovery from `ERROR_NO_MATCH` / `ERROR_SPEECH_TIMEOUT` / `ERROR_RECOGNIZER_BUSY`.
  4. **Ask-Before-Acting Confirmation Gate & Audit Trail (`holodroned_mcp.py`, `SOUL.md`, `audit_log.jsonl`, `STATE_AND_DECISION_LOG.md`):** Added server-side `_pending_mac_action` confirmation gate for all non-read-only Mac/destructive actions, updated `SOUL.md` & `SYSTEM_PROMPT` with explicit permission rules, and created `audit_log.jsonl` + this handoff ledger.
  5. **Calibration Check:** Queried `127.0.0.1:8765/screen-report` and filesystem; confirmed `last_screen_report.json` has not arrived on the Mac yet (`has_screen_report: false`). Waiting for Michael to tap **System → Report to Mac** while connected.
- **Why:**
  - Michael wanted richer, more varied skins (realistic/natural, kid-friendly androidy, and playable abstract art shapes) without losing the sleek holographic look.
  - Needing 2–3 screen taps to resume listening right after the companion spoke broke conversational flow.
  - Giving the companion real tools is great, but Michael requires explicit permission before any external, destructive, permanent, or unrecorded action, plus a complete timestamped audit & reasoning trail for seamless multi-agent handoff.

### `[2027-01-01 19:08 PST]` — **v9.3.0** (`versionCode = 93`) — *Actor: Michael + Gemini*
- **What changed:**
  1. **Closed-Loop Screen Calibration Pipeline (`HingeController.kt`, `HoloRenderer.kt`, `RemoteBridge.kt`, `HoloHud.kt`, `MainActivity.kt`, `holodroned_mcp.py`):** Captures Jetpack `FoldingFeature` hinge bounds + `isSeparating` + window metrics; auto-sends `screen_report` on WebSocket connect and fold/unfold posture transitions; adds HTTP `POST /screen-report` fallback across Tailscale/LAN; returns live `calibration_ack` to the Fold 8; un-hides `actionFeedback` toast when the drawer is open and renders inline `calibrationStatus` under **System → Report to Mac**; persists posture-keyed `screen_reports_by_posture.json` + `calibration_profile.json` on the MacBook hub with `GET /calibration-profile` and MCP `get_calibration_profile` / `apply_calibration_profile` tools; applies `set_calibration_profile` (`screen_width_m`, `screen_height_m`, `calibration_offset`, `neutral_eye_z_m`) directly to `HoloRenderer` + `HingeController` with DataStore persistence.
  2. **Smooth Low-Gray Hinge Sweet-Spot Animation (`HingeController.kt`, `HoloHud.kt`):** Added `HOLO_SWEET_SPOT_DEG = 115f` and `HOLO_SWEET_SPOT_MARGIN_DEG = 5.4f` (exact 3% margin of 180° fold travel: `109.6°–120.4°`). Built `HingeSweetSpotGuideOverlay` with a smooth OLED-friendly low-gray ambient wash, converging top/bottom light ribbons that glide to the hinge crease as you fold, an attention-grabbing silver-gray outward lock-in ripple + perimeter glow + haptic tick on entering the 3% sweet spot, and automatic fade-out to pure OLED black once settled.
  3. **+2 New Characters (Cast = 19):** Added **`Atlas (Astro Mech)`** and **`Mochi (Cloud Fox)`** in `StageActor.kt` and `holodroned_mcp.py`.
- **Why:**
  - Earlier calibration taps silently failed when WebSocket was offline and never fed back into the off-axis projection frustum.
  - Michael wanted an unmistakable, smooth low-gray visual cue while folding from unfolded into the exact 3% holographic sweet spot so he can lock the Fold 8 into optimal 3D viewing angle effortlessly.

---

## 4. Handoff Notes for Next Agent (Gemini / ChatGPT / Codex / Hermes / OpenClaw)
1. **Before editing code or flags:** Read this file and check `GET /health` + `GET /audit-log` on `127.0.0.1:8765`.
2. **When `last_screen_report.json` arrives:** Inspect `width_px`, `height_px`, `xdpi`, `ydpi`, `screen_width_m`, `screen_height_m`, and `fold_angle`, then update any hard-coded Fold 8 defaults in `HoloRenderer.kt` if they deviate from real hardware measurements — and log the calibration entry in Section 3 above.
3. **Every release iteration:** Preserve the standing rule of **+1 to 3 diverse new characters** (and never spoil the 4 surprise v9.0 characters in chat).
4. **Always keep synced:** Mirror any changes between `/Users/z3k3z/Applications/HoloDronedMCP/` (live daemon) and `/Users/z3k3z/Developer/HoloDroned/mcp-server/` (git repo), and append every new decision/flag change to this ledger.

## v9.4.0 (`versionCode = 94`) — Public Device Downloads OTA Persistence & +1 Companion (2027-01-01 19:24 PST)
- **Who / Why**: Requested by Michael after noticing that uninstalling HoloDroned (required when Android blocks in-place APK upgrades due to ephemeral GitHub Actions debug signing keys) wiped the app-private `cacheDir/updates/` directory and deleted the downloaded update APK.
- **Changes**:
  - `AppUpdater.kt`: Rewrote `downloadAndInstall()` to write downloaded APKs directly to the device's public `Downloads` directory via `MediaStore.Downloads.EXTERNAL_CONTENT_URI` (`Environment.DIRECTORY_DOWNLOADS`, `IS_PENDING = 1 -> 0`, SHA-256 verification before publishing, automatic cleanup on failure/mismatch). Launches Android's Package Installer directly from the `MediaStore` content URI so the APK remains in **My Files → Downloads** even after uninstalling HoloDroned.
  - `MainActivity.kt`: Passed `suggestedFilename = updateInfo.filename` to `AppUpdater.downloadAndInstall()` and bumped default version metadata to `9.4.0` (`94`).
  - `app/build.gradle.kts`: Bumped `versionCode = 94`, `versionName = "9.4.0"`.
  - `StageActor.kt`: Added 1 new diverse companion (**Zeph — Wind Sprite**, Cast = 20) per standing release rule.
- **Follow-up Note**: Ephemeral `~/.android/debug.keystore` generation on each GitHub Actions runner is the root cause of Android's in-place upgrade signature conflict (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). Adding a persistent `DEBUG_KEYSTORE_B64` GitHub Actions secret will also enable seamless in-place OTA updates without uninstalling.

- **Persistent CI Signing Keystore Added (`2027-01-01 19:29 PST`)**: Generated persistent PKCS12 Android debug keystore (`androiddebugkey`, valid 30 years until 2056-12-25, SHA-256 `47:07:62:BA:46:B0:85:49:20:2A:88:94:E8:75:24:26:24:2B:BD:37:61:39:59:F0:43:D9:7B:53:59:24:A3:E8`), backed up outside git at `/Users/z3k3z/Applications/HoloDronedMCP/holodroned-debug.keystore`, and wired `.github/workflows/build-apk.yml` to restore `$HOME/.android/debug.keystore` from GitHub Actions secret `DEBUG_KEYSTORE_B64` so all future CI builds share the same signing certificate for seamless in-place OTA updates.
