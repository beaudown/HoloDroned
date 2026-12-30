#!/usr/bin/env python3
"""MacBook MCP Server + Dual-Backend AI Voice Hub (Local LM Studio/Ollama + Gemini API)."""

import asyncio
import json
import os
import threading
import uuid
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

SYSTEM_PROMPT = (
    "You are a tiny, expressive 3D hologram companion living on a Galaxy Z Fold 8. "
    "Reply warmly in 1-2 short spoken sentences. Return ONLY valid JSON with keys: "
    "reply (string) and gesture (one of: wave, giggle, cheer, offer, appear)."
)

mcp = FastMCP("holodroned")

_bridge_loop: Optional[asyncio.AbstractEventLoop] = None
_active_ws: Any = None
_pending: dict[str, asyncio.Future] = {}
_last_state: dict[str, Any] = {}


async def _query_ai(user_text: str, backend: str) -> dict[str, str]:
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
            parsed = json.loads(raw)
            return {
                "reply": str(parsed.get("reply", raw)),
                "gesture": str(parsed.get("gesture", "wave")),
            }
    except Exception as exc:
        return {"reply": f"I heard you, though my MacBook AI backend wasn't reachable ({type(exc).__name__}).", "gesture": "wave"}


async def _ws_handler(websocket: Any) -> None:
    global _active_ws, _last_state
    _active_ws = websocket
    try:
        async for raw in websocket:
            msg = json.loads(raw)
            mtype = msg.get("type")
            if mtype == "state":
                _last_state = msg
            elif mtype == "user_speech":
                res = await _query_ai(msg.get("text", ""), msg.get("backend", "local_llm"))
                await websocket.send(json.dumps({"cmd": "speak_reply", "reply": res["reply"], "gesture": res["gesture"]}))
            req_id = msg.get("id")
            if req_id and req_id in _pending:
                fut = _pending.pop(req_id)
                if not fut.done():
                    fut.set_result(msg)
    finally:
        if _active_ws is websocket:
            _active_ws = None


async def _send_cmd(payload: dict[str, Any], timeout: float = 4.0) -> dict[str, Any]:
    if _active_ws is None:
        return {"error": "No HoloDroned device connected. Connect from the Fold 8 Voice & AI tab."}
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
def trigger_gesture(name: str = "wave") -> dict[str, Any]:
    """Trigger a character gesture: wave, giggle, cheer, offer, appear, listen, think, or nap."""
    return _call_bridge({"cmd": "trigger_gesture", "name": name})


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
def speak_as_actor(reply: str, gesture: str = "wave") -> dict[str, Any]:
    """Speak text aloud on the Fold 8 with talk animation and a synchronized gesture."""
    return _call_bridge({"cmd": "speak_reply", "reply": reply, "gesture": gesture})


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
        # Standalone WebSocket + AI bridge mode (stays alive under launchd / ServiceDock)
        print(f"HoloDroned WS/AI bridge listening on ws://{WS_HOST}:{WS_PORT} (Tailscale: ws://100.80.216.88:{WS_PORT})", flush=True)
        _start_ws_thread()
    else:
        threading.Thread(target=_start_ws_thread, daemon=True).start()
        mcp.run()
