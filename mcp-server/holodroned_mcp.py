#!/usr/bin/env python3
"""
HoloDroned MacBook MCP Server + Hybrid Voice Action Hub
- Live WebSocket bridge to Galaxy Z Fold 8 (ws://0.0.0.0:8765)
- Direct MacBook Voice Actions (apps, volume, media, dark mode, notes, clipboard, web, system status)
- Hybrid AI routing (fast-path intent engine + Local LM Studio/Ollama + Gemini API)
- Live 5s MacBook telemetry push for Fold 8 Flex Mode Desk Dashboard
"""

import asyncio
import datetime
import json
import os
import re
import subprocess
import threading
import urllib.parse
import uuid
from pathlib import Path
from typing import Any, Optional

import httpx
import websockets
from mcp.server.fastmcp import FastMCP

WS_HOST = os.environ.get("HOLODRONED_WS_HOST", "0.0.0.0")
WS_PORT = int(os.environ.get("HOLODRONED_WS_PORT", "8765"))
LOCAL_LLM_URL = os.environ.get("LOCAL_LLM_URL", "http://127.0.0.1:11434/v1/chat/completions")
LOCAL_LLM_MODEL = os.environ.get("LOCAL_LLM_MODEL", "hermes-rabbit:4b")
GEMINI_API_KEY = os.environ.get("GEMINI_API_KEY", "")
GEMINI_MODEL = os.environ.get("GEMINI_MODEL", "gemini-2.5-flash")
NOTES_FILE = Path.home() / "Documents" / "HoloDroned_Notes.md"

SYSTEM_PROMPT = (
    "You are a tiny, expressive 3D hologram companion living on a Galaxy Z Fold 8, connected to the user's MacBook Pro. "
    "Reply warmly in 1-2 short spoken sentences. Return ONLY valid JSON with keys:\n"
    "- reply (string): spoken response\n"
    "- gesture (string): one of wave, giggle, cheer, offer, appear, listen, think, nap\n"
    "- emotion (string): one of neutral, happy, curious, excited, calm, surprised\n"
    "- mac_action (optional object or null): {\"name\": \"open_app|volume|media|dark_mode|quick_note|web_search|mac_status\", \"arg\": \"...\"}\n"
    "- holo_action (optional object or null): {\"cmd\": \"set_cast|set_dance|set_mode|spawn_lantern|toss_prop|set_quality\", \"value\": \"...\"}"
)

mcp = FastMCP("holodroned")

_bridge_loop: Optional[asyncio.AbstractEventLoop] = None
_active_ws: Any = None
_pending: dict[str, asyncio.Future] = {}
_last_state: dict[str, Any] = {}


# ---------------------------------------------------------------------------
# MacBook System Actions & Live Telemetry
# ---------------------------------------------------------------------------

def _run_osascript(script: str, timeout: float = 4.0) -> tuple[bool, str]:
    try:
        res = subprocess.run(
            ["osascript", "-e", script],
            capture_output=True,
            text=True,
            timeout=timeout,
        )
        out = (res.stdout or res.stderr or "").strip()
        return res.returncode == 0, out
    except Exception as exc:
        return False, str(exc)


def _get_mac_telemetry() -> dict[str, Any]:
    battery_pct = -1
    charging = False
    try:
        pm = subprocess.run(["pmset", "-g", "batt"], capture_output=True, text=True, timeout=2.0).stdout
        m = re.search(r"(\d+)%", pm)
        if m:
            battery_pct = int(m.group(1))
        charging = ("AC Power" in pm) or ("charging;" in pm) or ("charged;" in pm)
    except Exception:
        pass

    cpu_load = 0.0
    try:
        cpu_load = round(os.getloadavg()[0], 2)
    except Exception:
        pass

    vol_pct = 50
    muted = False
    ok_v, out_v = _run_osascript(
        'set v to get volume settings\nreturn (output volume of v as string) & "," & (output muted of v as string)',
        timeout=2.0,
    )
    if ok_v and "," in out_v:
        parts = out_v.split(",")
        try:
            vol_pct = int(parts[0].strip())
            muted = parts[1].strip().lower() == "true"
        except Exception:
            pass

    front_app = ""
    ok_a, out_a = _run_osascript(
        'tell application "System Events" to get name of first application process whose frontmost is true',
        timeout=2.0,
    )
    if ok_a:
        front_app = out_a

    return {
        "type": "mac_telemetry",
        "battery_pct": battery_pct,
        "charging": charging,
        "cpu_load": cpu_load,
        "volume_pct": vol_pct,
        "muted": muted,
        "front_app": front_app or "macOS",
        "time": datetime.datetime.now().strftime("%I:%M %p").lstrip("0"),
    }


def _execute_mac_action(name: str, arg: str = "") -> dict[str, Any]:
    name = (name or "").strip().lower()
    arg = (arg or "").strip()

    if name == "open_app" and arg:
        res = subprocess.run(["open", "-a", arg], capture_output=True, text=True)
        ok = res.returncode == 0
        return {
            "ok": ok,
            "title": f"Opened {arg}" if ok else f"Could not open {arg}",
            "detail": f"Launched {arg} on MacBook" if ok else (res.stderr.strip() or "App not found"),
            "reply": f"Opening {arg} on your MacBook now." if ok else f"I couldn't find an app named {arg} on your MacBook.",
            "gesture": "offer" if ok else "wave",
            "emotion": "happy" if ok else "curious",
        }

    if name == "volume":
        low = arg.lower()
        if low == "mute":
            ok, _ = _run_osascript("set volume with output muted")
            return {"ok": ok, "title": "MacBook Muted", "detail": "Output audio muted", "reply": "Muted your MacBook.", "gesture": "offer", "emotion": "calm"}
        if low == "unmute":
            ok, _ = _run_osascript("set volume without output muted")
            return {"ok": ok, "title": "MacBook Unmuted", "detail": "Output audio restored", "reply": "Unmuted your MacBook.", "gesture": "offer", "emotion": "happy"}
        if low in ("up", "louder"):
            ok, _ = _run_osascript("set volume output volume ((output volume of (get volume settings)) + 12)")
            return {"ok": ok, "title": "Volume Up", "detail": "Increased MacBook volume", "reply": "Turned your MacBook volume up.", "gesture": "cheer", "emotion": "happy"}
        if low in ("down", "quieter", "lower"):
            ok, _ = _run_osascript("set volume output volume ((output volume of (get volume settings)) - 12)")
            return {"ok": ok, "title": "Volume Down", "detail": "Decreased MacBook volume", "reply": "Turned your MacBook volume down.", "gesture": "offer", "emotion": "calm"}
        m = re.search(r"(\d+)", low)
        if m:
            lvl = max(0, min(100, int(m.group(1))))
            ok, _ = _run_osascript(f"set volume output volume {lvl}")
            return {"ok": ok, "title": f"Volume → {lvl}%", "detail": f"Set MacBook output to {lvl}%", "reply": f"Set your MacBook volume to {lvl} percent.", "gesture": "offer", "emotion": "happy"}

    if name == "media":
        low = arg.lower()
        # Try Spotify first if running, then Apple Music, else System Events space fallback
        if low in ("play", "pause", "play_pause", "toggle"):
            script = (
                'if application "Spotify" is running then\n'
                '  tell application "Spotify" to playpause\n'
                '  return "Spotify"\n'
                'else if application "Music" is running then\n'
                '  tell application "Music" to playpause\n'
                '  return "Music"\n'
                'else\n'
                '  tell application "Music" to playpause\n'
                '  return "Music"\n'
                'end if'
            )
            ok, app = _run_osascript(script)
            return {"ok": ok, "title": f"{app or 'Media'} Play/Pause", "detail": "Toggled playback", "reply": f"Toggled playback in {app or 'Music'}.", "gesture": "cheer", "emotion": "happy"}
        if low in ("next", "skip"):
            script = (
                'if application "Spotify" is running then\n'
                '  tell application "Spotify" to next track\n'
                '  return "Spotify"\n'
                'else\n'
                '  tell application "Music" to next track\n'
                '  return "Music"\n'
                'end if'
            )
            ok, app = _run_osascript(script)
            return {"ok": ok, "title": "Next Track", "detail": f"Skipped track in {app or 'Media'}", "reply": "Skipped to the next track.", "gesture": "wave", "emotion": "excited"}
        if low in ("previous", "prev", "back"):
            script = (
                'if application "Spotify" is running then\n'
                '  tell application "Spotify" to previous track\n'
                '  return "Spotify"\n'
                'else\n'
                '  tell application "Music" to previous track\n'
                '  return "Music"\n'
                'end if'
            )
            ok, app = _run_osascript(script)
            return {"ok": ok, "title": "Previous Track", "detail": f"Previous track in {app or 'Media'}", "reply": "Went back to the previous track.", "gesture": "wave", "emotion": "happy"}

    if name == "dark_mode":
        ok, _ = _run_osascript('tell application "System Events" to tell appearance preferences to set dark mode to not dark mode')
        return {"ok": ok, "title": "Toggled Dark Mode", "detail": "Switched macOS appearance", "reply": "Toggled dark mode on your MacBook.", "gesture": "offer", "emotion": "happy"}

    if name == "quick_note" and arg:
        try:
            NOTES_FILE.parent.mkdir(parents=True, exist_ok=True)
            ts = datetime.datetime.now().strftime("%Y-%m-%d %H:%M")
            with NOTES_FILE.open("a", encoding="utf-8") as f:
                f.write(f"- [{ts}] {arg}\n")
            return {"ok": True, "title": "Saved Voice Note", "detail": arg[:60], "reply": f"Got it, I saved that note on your MacBook.", "gesture": "offer", "emotion": "happy"}
        except Exception as exc:
            return {"ok": False, "title": "Note Failed", "detail": str(exc), "reply": "I couldn't write that note right now.", "gesture": "wave", "emotion": "curious"}

    if name == "web_search" and arg:
        url = arg if arg.startswith("http") else f"https://www.google.com/search?q={urllib.parse.quote_plus(arg)}"
        res = subprocess.run(["open", url], capture_output=True, text=True)
        ok = res.returncode == 0
        return {"ok": ok, "title": "Opened on MacBook", "detail": arg[:60], "reply": f"Pulled up {arg} on your MacBook.", "gesture": "offer", "emotion": "happy"}

    if name == "mac_status":
        t = _get_mac_telemetry()
        batt = f"{t['battery_pct']}%{' (charging)' if t['charging'] else ''}" if t["battery_pct"] >= 0 else "AC power"
        detail = f"Battery {batt} • CPU {t['cpu_load']} • {t['front_app']}"
        return {
            "ok": True,
            "title": "MacBook Status",
            "detail": detail,
            "reply": f"Your MacBook is at {batt} with CPU load {t['cpu_load']}, and {t['front_app']} is in front.",
            "gesture": "wave",
            "emotion": "calm",
        }

    return {"ok": False, "title": "Unknown Action", "detail": f"{name} {arg}", "reply": "I didn't recognize that Mac action yet.", "gesture": "wave", "emotion": "curious"}


def _fast_path_voice_router(text: str) -> Optional[dict[str, Any]]:
    """Instant (<150ms) deterministic voice action router for reliable MacBook & Fold 8 commands."""
    raw = text.strip()
    low = raw.lower()

    # 1. MacBook Volume
    if re.search(r"\b(mute)\b", low) and "unmute" not in low:
        return {"mac_action": ("volume", "mute")}
    if re.search(r"\bunmute\b", low):
        return {"mac_action": ("volume", "unmute")}
    m_vol = re.search(r"\bvolume\s+(?:to\s+)?(\d{1,3})\b", low)
    if m_vol:
        return {"mac_action": ("volume", m_vol.group(1))}
    if re.search(r"\b(volume up|turn up|louder)\b", low):
        return {"mac_action": ("volume", "up")}
    if re.search(r"\b(volume down|turn down|quieter|softer)\b", low):
        return {"mac_action": ("volume", "down")}

    # 2. MacBook Media
    if re.search(r"\b(pause|play|resume)\s*(music|spotify|song|track|playback)?\b", low) and len(low.split()) <= 4:
        return {"mac_action": ("media", "play_pause")}
    if re.search(r"\b(next track|skip song|next song|skip track)\b", low):
        return {"mac_action": ("media", "next")}
    if re.search(r"\b(previous track|previous song|last song|go back a song)\b", low):
        return {"mac_action": ("media", "previous")}

    # 3. Open Mac App
    m_open = re.match(r"^(?:hey\s+\w+\s+)?(?:open|launch|start)\s+([a-z0-9 .+-]+)$", low)
    if m_open:
        app_name = m_open.group(1).strip().title()
        # Normalize common macOS app names
        aliases = {"Youtube": "Safari", "Vs Code": "Visual Studio Code", "Vscode": "Visual Studio Code", "Lm Studio": "LM Studio"}
        app_name = aliases.get(app_name, app_name)
        return {"mac_action": ("open_app", app_name)}

    # 4. Quick Note
    m_note = re.match(r"^(?:take a note|note that|save a note|remind me)\s*[:,-]?\s*(.+)$", raw, flags=re.IGNORECASE)
    if m_note:
        return {"mac_action": ("quick_note", m_note.group(1).strip())}

    # 5. Web Search on MacBook
    m_search = re.match(r"^(?:search|google|look up)\s+(.+?)(?:\s+on\s+(?:my\s+)?mac(?:book)?)?$", raw, flags=re.IGNORECASE)
    if m_search:
        return {"mac_action": ("web_search", m_search.group(1).strip())}

    # 6. Dark Mode & Mac Status
    if re.search(r"\b(dark mode|light mode|toggle appearance)\b", low):
        return {"mac_action": ("dark_mode", "toggle")}
    if re.search(r"\b(macbook status|mac status|battery|how is my mac|how's my mac)\b", low):
        return {"mac_action": ("mac_status", "")}

    # 7. Fold 8 Holo Controls by Voice
    for cast in ("pim", "juni", "mossy", "odette", "cosmo", "tuck", "kumo", "lumen"):
        if re.search(rf"\b(switch to|summon|be|change to)\s+{cast}\b", low):
            return {
                "holo_action": {"cmd": "set_cast", "name": cast},
                "reply": f"Switching to {cast.title()}!",
                "gesture": "appear",
                "emotion": "excited",
                "action_title": f"Cast → {cast.title()}",
                "action_detail": "Switched holographic companion",
            }
    if re.search(r"\b(release|spawn|launch)\s+(?:a\s+)?lantern\b", low):
        return {
            "holo_action": {"cmd": "spawn_lantern"},
            "reply": "Releasing a glowing lantern for you!",
            "gesture": "offer",
            "emotion": "happy",
            "action_title": "Lantern Released",
            "action_detail": "Spawned glowing sky lantern",
        }
    if re.search(r"\b(toss|throw|launch)\s+(?:an?\s+)?(orb|ball|prop)\b", low):
        return {
            "holo_action": {"cmd": "toss_prop"},
            "reply": "Launching a holo-orb!",
            "gesture": "cheer",
            "emotion": "excited",
            "action_title": "Holo-Orb Launched",
            "action_detail": "Tossed interactive physics orb",
        }
    if re.search(r"\b(stop dancing|no dance)\b", low):
        return {
            "holo_action": {"cmd": "set_dance", "style": "none"},
            "reply": "Taking a breather!",
            "gesture": "wave",
            "emotion": "calm",
            "action_title": "Dance Stopped",
            "action_detail": "Returned to idle stance",
        }
    for style in ("bounce", "sway", "spin", "robot", "float"):
        if re.search(rf"\b(dance\s+{style}|{style}\s+dance)\b", low):
            return {
                "holo_action": {"cmd": "set_dance", "style": style},
                "reply": f"Let's do the {style}!",
                "gesture": "cheer",
                "emotion": "excited",
                "action_title": f"Dance → {style.title()}",
                "action_detail": "Beat-synced choreography active",
            }
    if re.search(r"\b(start dancing|dance for me|dance)\b", low) and len(low.split()) <= 4:
        return {
            "holo_action": {"cmd": "set_dance", "style": "bounce"},
            "reply": "Let's dance!",
            "gesture": "cheer",
            "emotion": "excited",
            "action_title": "Dance → Bounce",
            "action_detail": "Beat-synced choreography active",
        }

    return None


def _extract_json_block(raw: str) -> dict[str, Any]:
    cleaned = raw.strip()
    if cleaned.startswith("```"):
        cleaned = re.sub(r"^```(?:json)?\s*", "", cleaned)
        cleaned = re.sub(r"\s*```$", "", cleaned)
    try:
        return json.loads(cleaned)
    except Exception:
        m = re.search(r"\{.*\}", cleaned, flags=re.DOTALL)
        if m:
            try:
                return json.loads(m.group(0))
            except Exception:
                pass
        return {"reply": cleaned[:220], "gesture": "wave", "emotion": "happy"}


async def _query_ai(user_text: str, backend: str) -> dict[str, Any]:
    # Fast-path deterministic voice commands first for instant reliability
    fast = _fast_path_voice_router(user_text)
    if fast is not None:
        if "mac_action" in fast:
            act_name, act_arg = fast["mac_action"]
            res = await asyncio.to_thread(_execute_mac_action, act_name, act_arg)
            return {
                "reply": res["reply"],
                "gesture": res["gesture"],
                "emotion": res["emotion"],
                "action_title": res["title"],
                "action_detail": res["detail"],
                "action_ok": res["ok"],
            }
        return {
            "reply": fast["reply"],
            "gesture": fast["gesture"],
            "emotion": fast["emotion"],
            "holo_action": fast.get("holo_action"),
            "action_title": fast.get("action_title", ""),
            "action_detail": fast.get("action_detail", ""),
            "action_ok": True,
        }

    # Conversational AI query (Local LM Studio/Ollama or Gemini API)
    try:
        async with httpx.AsyncClient(timeout=20.0) as client:
            if backend == "gemini_api" and GEMINI_API_KEY:
                url = f"https://generativelanguage.googleapis.com/v1beta/models/{GEMINI_MODEL}:generateContent?key={GEMINI_API_KEY}"
                body = {
                    "contents": [{"parts": [{"text": f"{SYSTEM_PROMPT}\nUser: {user_text}"}]}],
                    "generationConfig": {"responseMimeType": "application/json"},
                }
                r = await client.post(url, json=body)
                r.raise_for_status()
                raw = r.json()["candidates"][0]["content"]["parts"][0]["text"]
            else:
                body = {
                    "model": LOCAL_LLM_MODEL,
                    "messages": [
                        {"role": "system", "content": SYSTEM_PROMPT},
                        {"role": "user", "content": user_text},
                    ],
                    "temperature": 0.7,
                }
                r = await client.post(LOCAL_LLM_URL, json=body)
                r.raise_for_status()
                raw = r.json()["choices"][0]["message"]["content"]
            parsed = _extract_json_block(raw)
            out: dict[str, Any] = {
                "reply": str(parsed.get("reply", raw)),
                "gesture": str(parsed.get("gesture", "wave")),
                "emotion": str(parsed.get("emotion", "happy")),
            }
            mac_act = parsed.get("mac_action")
            if isinstance(mac_act, dict) and mac_act.get("name"):
                res = await asyncio.to_thread(_execute_mac_action, str(mac_act["name"]), str(mac_act.get("arg", "")))
                out["action_title"] = res["title"]
                out["action_detail"] = res["detail"]
                out["action_ok"] = res["ok"]
            holo_act = parsed.get("holo_action")
            if isinstance(holo_act, dict) and holo_act.get("cmd"):
                out["holo_action"] = holo_act
            return out
    except Exception as exc:
        return {
            "reply": f"I heard you, though my MacBook AI backend wasn't reachable ({type(exc).__name__}).",
            "gesture": "wave",
            "emotion": "curious",
        }


async def _telemetry_pusher(websocket: Any) -> None:
    try:
        while True:
            telem = await asyncio.to_thread(_get_mac_telemetry)
            await websocket.send(json.dumps(telem))
            await asyncio.sleep(5.0)
    except Exception:
        pass


async def _ws_handler(websocket: Any) -> None:
    global _active_ws, _last_state
    _active_ws = websocket
    telem_task = asyncio.create_task(_telemetry_pusher(websocket))
    try:
        async for raw in websocket:
            msg = json.loads(raw)
            mtype = msg.get("type")
            if mtype == "state":
                _last_state = msg
            elif mtype == "mac_action":
                res = await asyncio.to_thread(_execute_mac_action, msg.get("name", ""), msg.get("arg", ""))
                await websocket.send(json.dumps({
                    "cmd": "action_result",
                    "action_title": res["title"],
                    "action_detail": res["detail"],
                    "action_ok": res["ok"],
                }))
                # Push fresh telemetry right after a Mac control tap
                telem = await asyncio.to_thread(_get_mac_telemetry)
                await websocket.send(json.dumps(telem))
            elif mtype == "user_speech":
                res = await _query_ai(msg.get("text", ""), msg.get("backend", "local_llm"))
                if isinstance(res.get("holo_action"), dict):
                    await websocket.send(json.dumps(res["holo_action"]))
                await websocket.send(json.dumps({
                    "cmd": "speak_reply",
                    "reply": res["reply"],
                    "gesture": res.get("gesture", "wave"),
                    "emotion": res.get("emotion", "happy"),
                    "action_title": res.get("action_title", ""),
                    "action_detail": res.get("action_detail", ""),
                    "action_ok": res.get("action_ok", True),
                }))
            req_id = msg.get("id")
            if req_id and req_id in _pending:
                fut = _pending.pop(req_id)
                if not fut.done():
                    fut.set_result(msg)
    finally:
        telem_task.cancel()
        if _active_ws is websocket:
            _active_ws = None


async def _send_cmd(payload: dict[str, Any], timeout: float = 4.0) -> dict[str, Any]:
    if _active_ws is None:
        return {"error": "No HoloDroned device connected. Connect from the Fold 8 Voice tab."}
    req_id = uuid.uuid4().hex[:8]
    payload["id"] = req_id
    fut: asyncio.Future = asyncio.get_running_loop().create_future()
    _pending[req_id] = fut
    await _active_ws.send(json.dumps(payload))
    try:
        return await asyncio.wait_for(fut, timeout=timeout)
    except asyncio.TimeoutError:
        _pending.pop(req_id, None)
        return {"error": "Timed out waiting for Fold 8 response."}


def _call_bridge(payload: dict[str, Any]) -> dict[str, Any]:
    if _bridge_loop is None:
        return {"error": "Bridge event loop not started."}
    return asyncio.run_coroutine_threadsafe(_send_cmd(payload), _bridge_loop).result(timeout=5.0)


@mcp.tool()
def get_stage_state() -> dict[str, Any]:
    """Return active actor, .glb clip list, stage mode, voice source, hinge angle, and viewer count."""
    return _call_bridge({"cmd": "get_state"})


@mcp.tool()
def get_mac_status() -> dict[str, Any]:
    """Return live MacBook Pro battery, CPU load, volume, and frontmost application."""
    return _get_mac_telemetry()


@mcp.tool()
def run_mac_action(action: str, arg: str = "") -> dict[str, Any]:
    """Execute a safe MacBook action: open_app, volume (up/down/mute/unmute/0-100), media (play_pause/next/previous), dark_mode, quick_note, web_search, mac_status."""
    return _execute_mac_action(action, arg)


@mcp.tool()
def trigger_gesture(name: str = "wave") -> dict[str, Any]:
    """Trigger a character gesture: wave, giggle, cheer, offer, appear, listen, think, or nap."""
    return _call_bridge({"cmd": "trigger_gesture", "name": name})


@mcp.tool()
def set_emotion(emotion: str = "happy") -> dict[str, Any]:
    """Set character facial expression: neutral, happy, curious, excited, calm, or surprised."""
    return _call_bridge({"cmd": "set_emotion", "emotion": emotion})


@mcp.tool()
def play_animation(clip: str, loop: bool = True, speed: float = 1.0) -> dict[str, Any]:
    """Play an embedded animation clip by name or index on the active .glb/.gltf model."""
    return _call_bridge({"cmd": "play_animation", "clip": clip, "loop": loop, "speed": speed})


@mcp.tool()
def set_dance(style: str = "bounce", bpm: float = 108.0) -> dict[str, Any]:
    """Set beat-synced dance: bounce, sway, spin, robot, float, or none."""
    return _call_bridge({"cmd": "set_dance", "style": style, "bpm": bpm})


@mcp.tool()
def set_mode(mode: str = "companion") -> dict[str, Any]:
    """Switch HoloDroned mode: companion, real_object, focus, or model_viewer."""
    return _call_bridge({"cmd": "set_mode", "mode": mode})


@mcp.tool()
def set_cast(name: str = "pim") -> dict[str, Any]:
    """Switch procedural character: pim, juni, mossy, odette, cosmo, tuck, kumo, or lumen."""
    return _call_bridge({"cmd": "set_cast", "name": name})


@mcp.tool()
def spawn_lantern() -> dict[str, Any]:
    """Release a glowing floating paper lantern on the Fold 8."""
    return _call_bridge({"cmd": "spawn_lantern"})


@mcp.tool()
def toss_prop(vx: float = 0.04, vz: float = 0.05) -> dict[str, Any]:
    """Launch an interactive bouncing 3D Holo-Orb across the Fold 8 stage."""
    return _call_bridge({"cmd": "toss_prop", "vx": vx, "vz": vz})


@mcp.tool()
def speak_as_actor(reply: str, gesture: str = "wave", emotion: str = "happy") -> dict[str, Any]:
    """Speak text aloud on the Fold 8 with syllable-cadence lip-sync, emotion, and gesture."""
    return _call_bridge({"cmd": "speak_reply", "reply": reply, "gesture": gesture, "emotion": emotion})


@mcp.tool()
def set_hinge_sim(angle: Optional[float] = None) -> dict[str, Any]:
    """Simulate fold angle in degrees (85-180), or pass null for live hardware sensor."""
    return _call_bridge({"cmd": "set_hinge_sim", "angle": angle})


@mcp.tool()
def knock_haptic(heavy: bool = False) -> dict[str, Any]:
    """Trigger a glass-knock haptic pulse + knock sound on the Fold 8."""
    return _call_bridge({"cmd": "knock_haptic", "heavy": heavy})


def _start_ws_thread() -> None:
    global _bridge_loop
    loop = asyncio.new_event_loop()
    _bridge_loop = loop

    async def runner() -> None:
        async with websockets.serve(_ws_handler, WS_HOST, WS_PORT):
            await asyncio.Future()

    asyncio.set_event_loop(loop)
    loop.run_until_complete(runner())


if __name__ == "__main__":
    import sys
    if "--daemon" in sys.argv:
        print(f"HoloDroned WS/AI bridge listening on ws://{WS_HOST}:{WS_PORT} (Tailscale: ws://100.80.216.88:{WS_PORT})", flush=True)
        _start_ws_thread()
    else:
        threading.Thread(target=_start_ws_thread, daemon=True).start()
        mcp.run()
