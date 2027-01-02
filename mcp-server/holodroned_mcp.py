#!/usr/bin/env python3
"""
HoloDroned v9.4 MacBook MCP Server + Proactive Companion Hub & Control UI (Zero-Dependency Daemon Mode)
- Live WebSocket bridge to Galaxy Z Fold 8 (ws://0.0.0.0:8765) using stdlib asyncio RFC 6455
- Modern High-Contrast Dark Control UI (GET / and GET /ui) with Start / Stop / Start Over / Custom Configure
- Built-in HTTP Webhook (POST /notify), OTA APK Delivery, SOUL.md, Audit Log, & Calibration Sync
- Rolling 12-turn conversation memory + automatic HoloDroned_Notes.md context injection
"""

import asyncio
import base64
import datetime
import hashlib
import json
import os
import platform
import re
import socket
import struct
import subprocess
import threading
import urllib.parse
import urllib.request
import uuid
import webbrowser
from pathlib import Path
from typing import Any, Optional

_SCRIPT_DIR = Path(__file__).resolve().parent
_OS_NAME = platform.system()


def _load_dotenv() -> None:
    """Load optional .env file next to this script (zero external dependencies)."""
    env_path = _SCRIPT_DIR / ".env"
    if not env_path.exists():
        return
    try:
        for raw in env_path.read_text(encoding="utf-8").splitlines():
            line = raw.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            k, v = line.split("=", 1)
            k = k.strip()
            v = v.strip().strip('"').strip("'")
            if k and k not in os.environ:
                os.environ[k] = v
    except Exception:
        pass


_load_dotenv()

try:
    from mcp.server.fastmcp import FastMCP
    mcp: Any = FastMCP("holodroned")
except ImportError:
    class _DummyMCP:
        def tool(self):
            return lambda fn: fn

        def run(self):
            raise RuntimeError("Install 'mcp' package for stdio MCP mode, or run with --daemon.")

    mcp = _DummyMCP()

WS_HOST = os.environ.get("HOLODRONED_WS_HOST", "0.0.0.0")
WS_PORT = int(os.environ.get("HOLODRONED_WS_PORT", "8765"))
LOCAL_LLM_URL = os.environ.get("LOCAL_LLM_URL", "http://127.0.0.1:11434/v1/chat/completions")
LOCAL_LLM_MODEL = os.environ.get("LOCAL_LLM_MODEL", "hermes-rabbit:4b")
GEMINI_API_KEY = os.environ.get("GEMINI_API_KEY", "")
GEMINI_MODEL = os.environ.get("GEMINI_MODEL", "gemini-2.5-flash")
NOTES_FILE = Path(os.environ.get("HOLODRONED_NOTES_FILE", str(Path.home() / "Documents" / "HoloDroned_Notes.md")))
SCREEN_REPORT_FILE = _SCRIPT_DIR / "last_screen_report.json"
SCREEN_REPORTS_BY_POSTURE_FILE = _SCRIPT_DIR / "screen_reports_by_posture.json"
CALIBRATION_PROFILE_FILE = _SCRIPT_DIR / "calibration_profile.json"
DAEMON_CONFIG_FILE = _SCRIPT_DIR / "daemon_config.json"
CONTROL_UI_FILE = _SCRIPT_DIR / "control_ui.html"
SOUL_FILE = Path(os.environ.get("HOLODRONED_SOUL_FILE", str(_SCRIPT_DIR / "SOUL.md")))
UPDATES_DIR = Path(os.environ.get("HOLODRONED_UPDATES_DIR", str(_SCRIPT_DIR / "updates")))
AUDIT_LOG_FILE = Path(os.environ.get("HOLODRONED_AUDIT_LOG", str(_SCRIPT_DIR / "audit_log.jsonl")))
STATE_LOG_FILE = _SCRIPT_DIR / "STATE_AND_DECISION_LOG.md"
_apk_sha_cache: dict[str, tuple[float, int, str]] = {}
_started_at: float = datetime.datetime.now(datetime.timezone.utc).timestamp()
_bridge_enabled: bool = True
_DEFAULT_LOCAL_LLM_URL = LOCAL_LLM_URL
_DEFAULT_LOCAL_LLM_MODEL = LOCAL_LLM_MODEL
_DEFAULT_GEMINI_MODEL = GEMINI_MODEL
_PUBLIC_HOST_OVERRIDE = os.environ.get("HOLODRONED_PUBLIC_HOST", "").strip()


def _load_daemon_config() -> dict[str, Any]:
    global LOCAL_LLM_URL, LOCAL_LLM_MODEL, GEMINI_MODEL, _PUBLIC_HOST_OVERRIDE
    cfg: dict[str, Any] = {
        "local_llm_url": _DEFAULT_LOCAL_LLM_URL,
        "local_llm_model": _DEFAULT_LOCAL_LLM_MODEL,
        "gemini_model": _DEFAULT_GEMINI_MODEL,
        "public_host": os.environ.get("HOLODRONED_PUBLIC_HOST", "").strip(),
    }
    if DAEMON_CONFIG_FILE.exists():
        try:
            loaded = json.loads(DAEMON_CONFIG_FILE.read_text(encoding="utf-8"))
            if isinstance(loaded, dict):
                for k in ("local_llm_url", "local_llm_model", "gemini_model", "public_host"):
                    if k in loaded and isinstance(loaded[k], str):
                        cfg[k] = loaded[k].strip()
        except Exception:
            pass
    LOCAL_LLM_URL = cfg["local_llm_url"] or _DEFAULT_LOCAL_LLM_URL
    LOCAL_LLM_MODEL = cfg["local_llm_model"] or _DEFAULT_LOCAL_LLM_MODEL
    GEMINI_MODEL = cfg["gemini_model"] or _DEFAULT_GEMINI_MODEL
    _PUBLIC_HOST_OVERRIDE = cfg["public_host"]
    if _PUBLIC_HOST_OVERRIDE:
        os.environ["HOLODRONED_PUBLIC_HOST"] = _PUBLIC_HOST_OVERRIDE
    else:
        os.environ.pop("HOLODRONED_PUBLIC_HOST", None)
    return cfg


def _save_daemon_config(updates: dict[str, Any]) -> dict[str, Any]:
    cur = _load_daemon_config()
    for k in ("local_llm_url", "local_llm_model", "gemini_model", "public_host"):
        if k in updates and isinstance(updates[k], str):
            cur[k] = updates[k].strip()
    DAEMON_CONFIG_FILE.write_text(json.dumps(cur, indent=2), encoding="utf-8")
    return _load_daemon_config()


_load_daemon_config()

SYSTEM_PROMPT = (
    "You are a tiny, expressive 3D hologram companion living on a Galaxy Z Fold 8, connected to the user's MacBook Pro / Hermes AI hub. "
    "Embody your SOUL.md personality and demeanor naturally. Reply warmly in 1-2 short spoken sentences. "
    "PERMISSION RULE: Never assume silent permission for MacBook, system, destructive, permanent, or unrecorded actions. "
    "When proposing any mac_action (other than read-only mac_status), explain clearly what you want to do and ask Michael to confirm; the hub holds the action until he approves. "
    "Return ONLY valid JSON with keys:\n"
    "- reply (string): spoken response\n"
    "- gesture (string): one of wave, giggle, cheer, offer, appear, listen, think, nap\n"
    "- emotion (string): one of neutral, happy, curious, excited, calm, surprised\n"
    "- soul_growth (optional string or null): if the user shares a lasting preference, nickname, or trait for you to grow into, write 1 crisp sentence to save into SOUL.md; otherwise null\n"
    "- mac_action (optional object or null): {\"name\": \"open_app|volume|media|dark_mode|quick_note|web_search|mac_status\", \"arg\": \"...\"}\n"
    "- holo_action (optional object or null): {\"cmd\": \"set_cast|set_dance|set_mode|set_theme|set_ambient|set_body_style|set_skin_style|set_motion_style|set_battery_saver|spawn_lantern|toss_prop|roll_die|start_focus_macro|set_quality\", \"value\": \"...\"}"
)

_WS_MAGIC = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"

_bridge_loop: Optional[asyncio.AbstractEventLoop] = None
_active_ws: Optional["_StdlibWebSocket"] = None
_pending: dict[str, asyncio.Future] = {}
_last_state: dict[str, Any] = {}
_last_logged_state_sig: tuple[Any, ...] = ()
_last_screen_report: dict[str, Any] = {}
_chat_history: list[dict[str, str]] = []
_MAX_HISTORY_TURNS = 12
_low_batt_notified: bool = False
_pending_mac_action: Optional[dict[str, Any]] = None
_PENDING_ACTION_TTL_SEC = 120.0
_READ_ONLY_MAC_ACTIONS = {"mac_status"}


def _audit_log(
    actor: str,
    event: str,
    details: Optional[dict[str, Any]] = None,
    approved: Optional[bool] = None,
    reason: str = "",
) -> None:
    """Append a structured JSONL audit event (timestamp, actor, event, approval, reason, details)."""
    try:
        AUDIT_LOG_FILE.parent.mkdir(parents=True, exist_ok=True)
        entry = {
            "ts": datetime.datetime.now(datetime.timezone.utc).astimezone().isoformat(timespec="seconds"),
            "actor": actor,
            "event": event,
            "approved": approved,
            "reason": reason,
            "details": details or {},
        }
        with AUDIT_LOG_FILE.open("a", encoding="utf-8") as f:
            f.write(json.dumps(entry, ensure_ascii=False) + "\n")
    except Exception:
        pass


def _read_audit_log(limit: int = 100) -> list[dict[str, Any]]:
    try:
        if not AUDIT_LOG_FILE.exists():
            return []
        lines = AUDIT_LOG_FILE.read_text(encoding="utf-8").splitlines()
        out: list[dict[str, Any]] = []
        for raw in lines[-max(1, min(limit, 500)):]:
            raw = raw.strip()
            if not raw:
                continue
            try:
                out.append(json.loads(raw))
            except Exception:
                continue
        return out
    except Exception:
        return []


def _load_calibration_profile() -> dict[str, Any]:
    if CALIBRATION_PROFILE_FILE.exists():
        try:
            data = json.loads(CALIBRATION_PROFILE_FILE.read_text(encoding="utf-8"))
            if isinstance(data, dict):
                return data
        except Exception:
            pass
    return {
        "auto_apply": False,
        "screen_width_m": None,
        "screen_height_m": None,
        "calibration_offset": None,
        "neutral_eye_z_m": None,
        "observed_postures": {},
    }


def _record_screen_report(report: dict[str, Any], source: str = "websocket") -> dict[str, Any]:
    global _last_screen_report
    now_iso = datetime.datetime.now(datetime.timezone.utc).astimezone().isoformat(timespec="seconds")
    enriched = dict(report)
    enriched["received_at"] = now_iso
    enriched["transport"] = source
    w_px_val = enriched.get("width_px") or enriched.get("surface_w_px") or enriched.get("display_w_px")
    h_px_val = enriched.get("height_px") or enriched.get("surface_h_px") or enriched.get("display_h_px")
    ang_val = enriched.get("fold_angle") if enriched.get("fold_angle") is not None else enriched.get("hinge_angle_deg")
    if w_px_val is not None:
        enriched["width_px"] = w_px_val
    if h_px_val is not None:
        enriched["height_px"] = h_px_val
    if ang_val is not None:
        enriched["fold_angle"] = ang_val
    _last_screen_report = enriched
    ang_float = float(ang_val) if ang_val is not None else 180.0
    posture = str(enriched.get("posture") or ("stage" if ang_float < 160.0 else "flat_normal")).lower()
    try:
        SCREEN_REPORT_FILE.write_text(json.dumps(enriched, indent=2), encoding="utf-8")
    except Exception:
        pass
    by_posture: dict[str, Any] = {}
    if SCREEN_REPORTS_BY_POSTURE_FILE.exists():
        try:
            loaded = json.loads(SCREEN_REPORTS_BY_POSTURE_FILE.read_text(encoding="utf-8"))
            if isinstance(loaded, dict):
                by_posture = loaded
        except Exception:
            pass
    by_posture[posture] = enriched
    try:
        SCREEN_REPORTS_BY_POSTURE_FILE.write_text(json.dumps(by_posture, indent=2), encoding="utf-8")
    except Exception:
        pass
    prof = _load_calibration_profile()
    obs = prof.get("observed_postures") if isinstance(prof.get("observed_postures"), dict) else {}
    obs[posture] = {
        "device_model": enriched.get("device_model"),
        "width_px": w_px_val,
        "height_px": h_px_val,
        "xdpi": enriched.get("xdpi"),
        "ydpi": enriched.get("ydpi"),
        "screen_width_m": enriched.get("screen_width_m"),
        "screen_height_m": enriched.get("screen_height_m"),
        "fold_angle": ang_val,
        "split_ratio": enriched.get("split_ratio"),
        "hinge_bounds_px": enriched.get("hinge_bounds_px"),
        "hinge_separating": enriched.get("hinge_separating"),
        "received_at": now_iso,
        "transport": source,
    }
    prof["observed_postures"] = obs
    prof["last_posture"] = posture
    prof["updated_at"] = now_iso
    try:
        CALIBRATION_PROFILE_FILE.write_text(json.dumps(prof, indent=2), encoding="utf-8")
    except Exception:
        pass
    w_px = w_px_val if w_px_val is not None else "?"
    h_px = h_px_val if h_px_val is not None else "?"
    ang = ang_val if ang_val is not None else "?"
    summary = f"{posture} {w_px}x{h_px} @ {ang} deg ({source})"
    _audit_log(
        "fold8",
        "screen_report_received",
        {
            "posture": posture,
            "transport": source,
            "width_px": w_px_val,
            "height_px": h_px_val,
            "screen_width_m": enriched.get("screen_width_m"),
            "screen_height_m": enriched.get("screen_height_m"),
            "fold_angle": ang_val,
            "hinge_bounds_px": enriched.get("hinge_bounds_px"),
        },
        approved=True,
        reason=f"Calibration data saved ({summary})",
    )
    return {"ok": True, "posture": posture, "summary": summary, "file": str(SCREEN_REPORT_FILE), "profile_file": str(CALIBRATION_PROFILE_FILE)}


def _describe_mac_action(name: str, arg: str = "") -> str:
    n = (name or "").strip().lower()
    a = (arg or "").strip()
    if n == "open_app":
        return f"open {a} on your MacBook"
    if n == "volume":
        return f"change your MacBook volume ({a})"
    if n == "media":
        return f"control MacBook media playback ({a})"
    if n == "dark_mode":
        return "toggle Dark Mode on your MacBook"
    if n == "quick_note":
        return f"save the note '{a[:60]}' to HoloDroned_Notes.md"
    if n == "web_search":
        return f"open a browser search for '{a[:60]}' on your MacBook"
    if n == "clear_memory":
        return "permanently clear our rolling conversation memory"
    return f"run Mac action '{n}' ({a})"


# ---------------------------------------------------------------------------
# Zero-Dependency RFC 6455 Asyncio WebSocket + HTTP Webhook Server
# ---------------------------------------------------------------------------

class _StdlibWebSocket:
    def __init__(self, reader: asyncio.StreamReader, writer: asyncio.StreamWriter) -> None:
        self._reader = reader
        self._writer = writer
        self._write_lock = asyncio.Lock()
        self.closed = False

    async def send(self, text: str) -> None:
        if self.closed:
            return
        await self._send_frame(0x1, text.encode("utf-8"))

    async def _send_frame(self, opcode: int, payload: bytes) -> None:
        if self.closed:
            return
        length = len(payload)
        header = bytearray([0x80 | (opcode & 0x0F)])
        if length < 126:
            header.append(length)
        elif length < 65536:
            header.append(126)
            header.extend(struct.pack("!H", length))
        else:
            header.append(127)
            header.extend(struct.pack("!Q", length))
        async with self._write_lock:
            self._writer.write(bytes(header) + payload)
            await self._writer.drain()

    async def recv_text(self) -> Optional[str]:
        while not self.closed:
            try:
                head = await self._reader.readexactly(2)
            except (asyncio.IncompleteReadError, ConnectionError, OSError):
                self.closed = True
                return None

            b1, b2 = head[0], head[1]
            opcode = b1 & 0x0F
            masked = (b2 & 0x80) != 0
            length = b2 & 0x7F
            if length == 126:
                length = struct.unpack("!H", await self._reader.readexactly(2))[0]
            elif length == 127:
                length = struct.unpack("!Q", await self._reader.readexactly(8))[0]

            mask_key = await self._reader.readexactly(4) if masked else b""
            data = await self._reader.readexactly(length) if length > 0 else b""
            if masked and length > 0:
                data = bytes(b ^ mask_key[i & 3] for i, b in enumerate(data))

            if opcode == 0x8:  # Close
                try:
                    await self._send_frame(0x8, b"")
                except Exception:
                    pass
                self.closed = True
                return None
            if opcode == 0x9:  # Ping -> Pong (keeps OkHttp 20s ping alive)
                await self._send_frame(0xA, data)
                continue
            if opcode == 0xA:  # Pong
                continue
            if opcode == 0x1:  # Text
                return data.decode("utf-8", errors="replace")
        return None

    async def close(self) -> None:
        self.closed = True
        try:
            self._writer.close()
            await self._writer.wait_closed()
        except Exception:
            pass


async def _send_http_json(writer: asyncio.StreamWriter, status: str, payload: dict[str, Any]) -> None:
    body = json.dumps(payload).encode("utf-8")
    resp = (
        f"HTTP/1.1 {status}\r\n"
        "Content-Type: application/json\r\n"
        "Cache-Control: no-store\r\n"
        f"Content-Length: {len(body)}\r\n"
        "Connection: close\r\n\r\n"
    ).encode("ascii") + body
    try:
        writer.write(resp)
        await writer.drain()
    except (BrokenPipeError, ConnectionResetError, OSError):
        pass
    finally:
        try:
            writer.close()
        except Exception:
            pass


async def _send_http_html(writer: asyncio.StreamWriter, status: str, html_text: str) -> None:
    body = html_text.encode("utf-8")
    resp = (
        f"HTTP/1.1 {status}\r\n"
        "Content-Type: text/html; charset=utf-8\r\n"
        "Cache-Control: no-store\r\n"
        f"Content-Length: {len(body)}\r\n"
        "Connection: close\r\n\r\n"
    ).encode("ascii") + body
    try:
        writer.write(resp)
        await writer.drain()
    except (BrokenPipeError, ConnectionResetError, OSError):
        pass
    finally:
        try:
            writer.close()
        except Exception:
            pass


async def _deliver_notification(data: dict[str, Any]) -> dict[str, Any]:
    if _active_ws is None or _active_ws.closed:
        return {"ok": True, "delivered": False, "reason": "No Fold 8 connected"}
    if data.get("toss_orb"):
        await _active_ws.send(json.dumps({"cmd": "toss_prop", "vx": 0.05, "vz": 0.05}))
    if data.get("spawn_lantern"):
        await _active_ws.send(json.dumps({"cmd": "spawn_lantern"}))
    await _active_ws.send(json.dumps({
        "cmd": "speak_reply",
        "reply": str(data.get("reply", data.get("title", "Notification received."))),
        "gesture": str(data.get("gesture", "cheer")),
        "emotion": str(data.get("emotion", "excited")),
        "action_title": str(data.get("title", "Webhook Alert")),
        "action_detail": str(data.get("detail", "")),
        "action_ok": bool(data.get("ok", True)),
    }))
    return {"ok": True, "delivered": True}


async def _accept_websocket(reader: asyncio.StreamReader, writer: asyncio.StreamWriter) -> None:
    global _bridge_enabled, _pending_mac_action, _active_ws, _started_at
    try:
        raw_req = await asyncio.wait_for(reader.readuntil(b"\r\n\r\n"), timeout=5.0)
    except Exception:
        writer.close()
        return

    lines = raw_req.decode("latin-1", errors="ignore").split("\r\n")
    req_line = lines[0] if lines else ""
    parts = req_line.split(" ")
    method = parts[0].upper() if len(parts) >= 1 else "GET"
    path = parts[1].split("?")[0] if len(parts) >= 2 else "/"

    headers: dict[str, str] = {}
    for line in lines[1:]:
        if ":" in line:
            k, v = line.split(":", 1)
            headers[k.strip().lower()] = v.strip()

    ws_key = headers.get("sec-websocket-key")
    if not ws_key:
        if method == "POST" and path == "/notify":
            content_len = int(headers.get("content-length", "0") or "0")
            body_bytes = await reader.readexactly(min(content_len, 65536)) if content_len > 0 else b"{}"
            try:
                data = json.loads(body_bytes.decode("utf-8", errors="replace"))
            except Exception:
                await _send_http_json(writer, "400 Bad Request", {"ok": False, "error": "Invalid JSON"})
                return
            result = await _deliver_notification(data if isinstance(data, dict) else {})
            await _send_http_json(writer, "200 OK", result)
            return

        if method == "GET" and path == "/updates/latest":
            info = await asyncio.to_thread(_find_latest_apk)
            await _send_http_json(writer, "200 OK", info)
            return

        if method == "GET" and path == "/updates/download":
            info = await asyncio.to_thread(_find_latest_apk)
            apk_path_str = info.get("_path", "")
            if not info.get("available") or not apk_path_str or not Path(apk_path_str).exists():
                await _send_http_json(writer, "404 Not Found", {"ok": False, "error": "No APK staged on daemon"})
                return
            apk_path = Path(apk_path_str)
            size = apk_path.stat().st_size
            _audit_log("daemon", "ota_download", {"filename": apk_path.name, "size_bytes": size}, approved=True, reason="OTA APK requested by Fold 8")
            hdr = (
                "HTTP/1.1 200 OK\r\n"
                "Content-Type: application/vnd.android.package-archive\r\n"
                f"Content-Disposition: attachment; filename=\"{apk_path.name}\"\r\n"
                f"Content-Length: {size}\r\n"
                "Connection: close\r\n\r\n"
            ).encode("ascii")
            writer.write(hdr)
            await writer.drain()
            with apk_path.open("rb") as f:
                while True:
                    chunk = f.read(65536)
                    if not chunk:
                        break
                    writer.write(chunk)
                    await writer.drain()
            writer.close()
            return

        if method == "GET" and path == "/soul":
            soul_text = await asyncio.to_thread(_load_soul_context, False)
            await _send_http_json(writer, "200 OK", {"ok": bool(soul_text), "file": str(SOUL_FILE), "content": soul_text})
            return

        if method == "GET" and path == "/audit-log":
            entries = await asyncio.to_thread(_read_audit_log, 100)
            await _send_http_json(writer, "200 OK", {
                "ok": True,
                "count": len(entries),
                "file": str(AUDIT_LOG_FILE),
                "entries": entries,
            })
            return

        if method == "POST" and path == "/screen-report":
            content_len = int(headers.get("content-length", "0") or "0")
            body_bytes = await reader.readexactly(min(content_len, 65536)) if content_len > 0 else b"{}"
            try:
                data = json.loads(body_bytes.decode("utf-8", errors="replace"))
            except Exception:
                await _send_http_json(writer, "400 Bad Request", {"ok": False, "error": "Invalid JSON"})
                return
            res = await asyncio.to_thread(_record_screen_report, data if isinstance(data, dict) else {}, "http")
            await _send_http_json(writer, "200 OK", res)
            return

        if method == "GET" and path == "/screen-report":
            report = _last_screen_report
            if not report and SCREEN_REPORT_FILE.exists():
                try:
                    report = json.loads(SCREEN_REPORT_FILE.read_text(encoding="utf-8"))
                except Exception:
                    report = {}
            by_posture = {}
            if SCREEN_REPORTS_BY_POSTURE_FILE.exists():
                try:
                    by_posture = json.loads(SCREEN_REPORTS_BY_POSTURE_FILE.read_text(encoding="utf-8"))
                except Exception:
                    by_posture = {}
            await _send_http_json(writer, "200 OK", {
                "ok": bool(report) or bool(by_posture),
                "report": report,
                "by_posture": by_posture,
                "file": str(SCREEN_REPORT_FILE),
            })
            return

        if method == "GET" and path == "/calibration-profile":
            prof = await asyncio.to_thread(_load_calibration_profile)
            await _send_http_json(writer, "200 OK", {
                "ok": True,
                "file": str(CALIBRATION_PROFILE_FILE),
                "profile": prof,
            })
            return

        if method == "GET" and path == "/api/config":
            cfg = await asyncio.to_thread(_load_daemon_config)
            cal = await asyncio.to_thread(_load_calibration_profile)
            await _send_http_json(writer, "200 OK", {"ok": True, "config": cfg, "calibration": cal})
            return

        if method == "POST" and path == "/api/config":
            content_len = int(headers.get("content-length", "0") or "0")
            body_bytes = await reader.readexactly(min(content_len, 65536)) if content_len > 0 else b"{}"
            try:
                data = json.loads(body_bytes.decode("utf-8", errors="replace"))
            except Exception:
                await _send_http_json(writer, "400 Bad Request", {"ok": False, "error": "Invalid JSON"})
                return
            cfg_in = data.get("config") if isinstance(data, dict) else None
            cal_in = data.get("calibration") if isinstance(data, dict) else None
            cfg = await asyncio.to_thread(_save_daemon_config, cfg_in if isinstance(cfg_in, dict) else {})
            cal = await asyncio.to_thread(_load_calibration_profile)
            if isinstance(cal_in, dict):
                for k in ("screen_width_m", "screen_height_m", "calibration_offset", "neutral_eye_z_m"):
                    if k in cal_in:
                        cal[k] = cal_in[k]
                if "auto_apply" in cal_in:
                    cal["auto_apply"] = bool(cal_in["auto_apply"])
                cal["updated_at"] = datetime.datetime.now(datetime.timezone.utc).astimezone().isoformat(timespec="seconds")
                CALIBRATION_PROFILE_FILE.write_text(json.dumps(cal, indent=2), encoding="utf-8")
                if _active_ws is not None and not _active_ws.closed and any(cal.get(k) is not None for k in ("screen_width_m", "screen_height_m", "calibration_offset", "neutral_eye_z_m")):
                    try:
                        await _active_ws.send(json.dumps({
                            "cmd": "set_calibration_profile",
                            "screen_width_m": cal.get("screen_width_m"),
                            "screen_height_m": cal.get("screen_height_m"),
                            "calibration_offset": cal.get("calibration_offset"),
                            "neutral_eye_z_m": cal.get("neutral_eye_z_m"),
                        }))
                    except Exception:
                        pass
            _audit_log("ui", "config_updated", {"config": cfg, "auto_apply": cal.get("auto_apply")}, approved=True, reason="Updated via Control UI")
            await _send_http_json(writer, "200 OK", {"ok": True, "message": "Configuration saved and applied.", "config": cfg, "calibration": cal})
            return

        if method == "POST" and path == "/api/control":
            content_len = int(headers.get("content-length", "0") or "0")
            body_bytes = await reader.readexactly(min(content_len, 65536)) if content_len > 0 else b"{}"
            try:
                data = json.loads(body_bytes.decode("utf-8", errors="replace"))
            except Exception:
                await _send_http_json(writer, "400 Bad Request", {"ok": False, "error": "Invalid JSON"})
                return
            action = str((data or {}).get("action", "")).strip().lower()
            if action == "start":
                _bridge_enabled = True
                _audit_log("ui", "daemon_started", {}, approved=True, reason="Bridge resumed from Control UI")
                await _send_http_json(writer, "200 OK", {"ok": True, "bridge_enabled": True, "message": "Daemon started. Listening for Galaxy Z Fold 8."})
                return
            if action == "stop":
                _bridge_enabled = False
                if _active_ws is not None and not _active_ws.closed:
                    await _active_ws.close()
                    _active_ws = None
                _audit_log("ui", "daemon_stopped", {}, approved=True, reason="Bridge paused from Control UI")
                await _send_http_json(writer, "200 OK", {"ok": True, "bridge_enabled": False, "message": "Daemon stopped. Bridge paused cleanly."})
                return
            if action == "restart":
                _bridge_enabled = True
                _pending_mac_action = None
                _chat_history.clear()
                _apk_sha_cache.clear()
                _started_at = datetime.datetime.now(datetime.timezone.utc).timestamp()
                if _active_ws is not None and not _active_ws.closed:
                    await _active_ws.close()
                    _active_ws = None
                await asyncio.to_thread(_load_daemon_config)
                await asyncio.to_thread(_load_calibration_profile)
                await asyncio.to_thread(_find_latest_apk)
                _audit_log("ui", "daemon_restarted", {}, approved=True, reason="Start Over triggered from Control UI")
                await _send_http_json(writer, "200 OK", {"ok": True, "bridge_enabled": True, "message": "Started over: reloaded config, calibration, OTA, and reset bridge."})
                return
            await _send_http_json(writer, "400 Bad Request", {"ok": False, "error": f"Unknown control action: {action}"})
            return

        if method == "POST" and path == "/api/pending-action":
            content_len = int(headers.get("content-length", "0") or "0")
            body_bytes = await reader.readexactly(min(content_len, 65536)) if content_len > 0 else b"{}"
            try:
                data = json.loads(body_bytes.decode("utf-8", errors="replace"))
            except Exception:
                await _send_http_json(writer, "400 Bad Request", {"ok": False, "error": "Invalid JSON"})
                return
            decision = str((data or {}).get("decision", "")).strip().lower()
            if _pending_mac_action is None:
                await _send_http_json(writer, "200 OK", {"ok": True, "message": "No pending action to resolve."})
                return
            pending = _pending_mac_action
            _pending_mac_action = None
            if decision == "approve":
                _audit_log("ui", "action_confirmed", pending, approved=True, reason="Approved from Control UI")
                if pending["name"] == "clear_memory":
                    _chat_history.clear()
                    await _send_http_json(writer, "200 OK", {"ok": True, "message": "Conversation memory cleared."})
                    return
                res = await asyncio.to_thread(_execute_mac_action, pending["name"], pending["arg"])
                _audit_log("companion", "action_executed", {"name": pending["name"], "arg": pending["arg"], "ok": res["ok"], "title": res["title"]}, approved=True, reason="Approved from Control UI")
                await _send_http_json(writer, "200 OK", {"ok": res["ok"], "message": res["title"] + ": " + res["detail"]})
                return
            _audit_log("ui", "action_cancelled", pending, approved=False, reason="Denied from Control UI")
            await _send_http_json(writer, "200 OK", {"ok": True, "message": "Pending action denied."})
            return

        if method == "GET" and path == "/health":
            telem = await asyncio.to_thread(_get_mac_telemetry)
            ips = await asyncio.to_thread(_detect_host_ips)
            apk_info = await asyncio.to_thread(_find_latest_apk)
            prof = await asyncio.to_thread(_load_calibration_profile)
            obs_postures = list(prof.get("observed_postures", {}).keys()) if isinstance(prof.get("observed_postures"), dict) else []
            uptime = max(0, int(datetime.datetime.now(datetime.timezone.utc).timestamp() - _started_at))
            await _send_http_json(writer, "200 OK", {
                "ok": True,
                "version": "v9.4-portable-ota-soul-audit-cal-ui",
                "bridge_enabled": _bridge_enabled,
                "uptime_sec": uptime,
                "platform": _OS_NAME,
                "hostname": socket.gethostname(),
                "tailscale_ip": ips.get("tailscale_ip", ""),
                "lan_ip": ips.get("lan_ip", ""),
                "port": WS_PORT,
                "fold_connected": _active_ws is not None and not _active_ws.closed,
                "has_screen_report": bool(_last_screen_report) or SCREEN_REPORT_FILE.exists(),
                "calibration_postures": obs_postures,
                "calibration_profile_loaded": CALIBRATION_PROFILE_FILE.exists(),
                "soul_loaded": SOUL_FILE.exists(),
                "audit_log_file": str(AUDIT_LOG_FILE),
                "state_log_file": str(STATE_LOG_FILE),
                "pending_action": _pending_mac_action["description"] if _pending_mac_action else None,
                "ota_apk_available": bool(apk_info.get("available")),
                "ota_apk_name": apk_info.get("filename", ""),
                "history_turns": len(_chat_history) // 2,
                "telemetry": telem,
            })
            return

        accept_hdr = headers.get("accept", "").lower()
        if method == "GET" and (path == "/ui" or (path == "/" and "text/html" in accept_hdr)):
            if CONTROL_UI_FILE.exists():
                html_text = await asyncio.to_thread(CONTROL_UI_FILE.read_text, "utf-8")
                await _send_http_html(writer, "200 OK", html_text)
                return

        await _send_http_json(writer, "200 OK", {
            "service": "HoloDroned v9.4 WS, OTA Update, Soul, Audit, Calibration & Control UI Hub",
            "endpoints": ["ws://host:8765", "GET /ui", "GET /health", "GET /api/config", "POST /api/config", "POST /api/control", "GET /updates/latest", "GET /updates/download", "GET /soul", "GET /audit-log", "GET /screen-report", "POST /screen-report", "GET /calibration-profile", "POST /notify"],
        })
        return

    if not _bridge_enabled:
        await _send_http_json(writer, "503 Service Unavailable", {"ok": False, "error": "HoloDroned bridge is stopped. Click Start in Control UI."})
        return

    accept = base64.b64encode(hashlib.sha1((ws_key + _WS_MAGIC).encode("ascii")).digest()).decode("ascii")
    resp = (
        "HTTP/1.1 101 Switching Protocols\r\n"
        "Upgrade: websocket\r\n"
        "Connection: Upgrade\r\n"
        f"Sec-WebSocket-Accept: {accept}\r\n\r\n"
    )
    try:
        writer.write(resp.encode("ascii"))
        await writer.drain()
    except (BrokenPipeError, ConnectionResetError, OSError):
        try:
            writer.close()
        except Exception:
            pass
        return

    ws = _StdlibWebSocket(reader, writer)
    try:
        await _ws_handler(ws)
    finally:
        await ws.close()


# ---------------------------------------------------------------------------
# MacBook System Actions, Notes Context & Live Telemetry
# ---------------------------------------------------------------------------

def _load_soul_context(for_prompt: bool = True) -> str:
    try:
        if not SOUL_FILE.exists():
            return ""
        text = SOUL_FILE.read_text(encoding="utf-8").strip()
        if not text:
            return ""
        return ("\n--- SOUL.md (Living Companion Identity) ---\n" + text[:3200] + "\n--- END SOUL.md ---\n") if for_prompt else text
    except Exception:
        return ""


def _append_soul_growth(note: str) -> bool:
    clean = " ".join((note or "").strip().split())
    if not clean or len(clean) < 6:
        return False
    try:
        SOUL_FILE.parent.mkdir(parents=True, exist_ok=True)
        existing = SOUL_FILE.read_text(encoding="utf-8") if SOUL_FILE.exists() else "# HoloDroned Soul (`SOUL.md`)\n\n## Evolving Memory & Learned Traits\n"
        if clean.lower() in existing.lower():
            return False
        stamp = datetime.datetime.now().strftime("%Y-%m-%d")
        entry = f"- [{stamp}] {clean}\n"
        if "## Evolving Memory & Learned Traits" not in existing:
            existing = existing.rstrip() + "\n\n## Evolving Memory & Learned Traits\n"
        SOUL_FILE.write_text(existing.rstrip() + "\n" + entry, encoding="utf-8")
        return True
    except Exception:
        return False


def _sha256_file(path: Path) -> str:
    st = path.stat()
    key = str(path)
    cached = _apk_sha_cache.get(key)
    if cached and cached[0] == st.st_mtime and cached[1] == st.st_size:
        return cached[2]
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    digest = h.hexdigest()
    _apk_sha_cache[key] = (st.st_mtime, st.st_size, digest)
    return digest


def _parse_apk_version(name: str) -> tuple[str, int]:
    m = re.search(r"v?(\d+)\.(\d+)(?:\.(\d+))?", name, flags=re.IGNORECASE)
    if m:
        maj, minor = int(m.group(1)), int(m.group(2))
        patch = int(m.group(3)) if m.group(3) else 0
        return f"{maj}.{minor}.{patch}", maj * 10 + minor
    m2 = re.search(r"(\d+)", name)
    if m2:
        n = int(m2.group(1))
        return f"{n}.0.0", n * 10
    return "latest", 0


def _find_latest_apk() -> dict[str, Any]:
    """Locate the newest HoloDroned APK in updates/ (or ~/Downloads) for LAN/Tailscale OTA delivery."""
    UPDATES_DIR.mkdir(parents=True, exist_ok=True)
    manifest_path = UPDATES_DIR / "latest.json"
    manifest: dict[str, Any] = {}
    if manifest_path.exists():
        try:
            manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        except Exception:
            manifest = {}

    candidates: list[Path] = []
    for p in UPDATES_DIR.glob("*.apk"):
        if p.is_file():
            candidates.append(p)
    dl_dir = Path.home() / "Downloads"
    if dl_dir.exists():
        for pat in ("*HoloDroned*.apk", "*holodroned*.apk", "app-debug*.apk"):
            for p in dl_dir.glob(pat):
                if p.is_file():
                    candidates.append(p)

    if not candidates:
        return {
            "ok": True,
            "available": False,
            "message": f"No APK staged yet. Drop a HoloDroned .apk into {UPDATES_DIR} or ~/Downloads.",
            "updates_dir": str(UPDATES_DIR),
        }

    newest = max(candidates, key=lambda p: p.stat().st_mtime)
    st = newest.stat()
    v_name, v_code = _parse_apk_version(newest.name)
    if manifest.get("filename") == newest.name:
        v_name = str(manifest.get("version_name") or v_name)
        v_code = int(manifest.get("version_code") or v_code)
    return {
        "ok": True,
        "available": True,
        "version_name": v_name,
        "version_code": v_code,
        "filename": newest.name,
        "size_bytes": st.st_size,
        "sha256": _sha256_file(newest),
        "published_at": datetime.datetime.fromtimestamp(st.st_mtime).isoformat(timespec="seconds"),
        "changelog": str(manifest.get("changelog", "")),
        "download_path": "/updates/download",
        "source_dir": str(newest.parent),
        "_path": str(newest),
    }


def _recent_notes_context(max_lines: int = 5) -> str:
    try:
        if not NOTES_FILE.exists():
            return ""
        lines = [ln.strip() for ln in NOTES_FILE.read_text(encoding="utf-8").splitlines() if ln.strip()]
        if not lines:
            return ""
        return "\nRecent user notes:\n" + "\n".join(lines[-max_lines:])
    except Exception:
        return ""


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


def _detect_host_ips() -> dict[str, str]:
    """Auto-detect Tailscale IPv4 and local LAN IPv4 so this daemon is portable across machines."""
    ipv4_re = re.compile(r"^\d{1,3}(?:\.\d{1,3}){3}$")
    ts_ip = os.environ.get("HOLODRONED_PUBLIC_HOST", "").strip()
    if ts_ip and not ipv4_re.match(ts_ip):
        ts_ip = ""
    if not ts_ip and _OS_NAME == "Darwin":
        try:
            out = subprocess.run(["/sbin/ifconfig"], capture_output=True, text=True, timeout=2.0).stdout
            for m in re.finditer(r"inet (100\.(?:6[4-9]|[7-9]\d|1[01]\d|12[0-7])\.\d+\.\d+)", out):
                ts_ip = m.group(1)
                break
        except Exception:
            pass
    if not ts_ip:
        for cmd in (["tailscale", "ip", "-4"], ["/opt/homebrew/bin/tailscale", "ip", "-4"], ["/usr/local/bin/tailscale", "ip", "-4"]):
            try:
                res = subprocess.run(cmd, capture_output=True, text=True, timeout=2.0)
                if res.returncode == 0:
                    for ln in res.stdout.splitlines():
                        ln = ln.strip()
                        if ipv4_re.match(ln):
                            ts_ip = ln
                            break
                    if ts_ip:
                        break
            except Exception:
                pass
    lan_ip = ""
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("8.8.8.8", 80))
        lan_ip = s.getsockname()[0]
        s.close()
    except Exception:
        try:
            lan_ip = socket.gethostbyname(socket.gethostname())
        except Exception:
            lan_ip = "127.0.0.1"
    return {"tailscale_ip": ts_ip, "lan_ip": lan_ip}


def _run_powershell(cmd: str, timeout: float = 4.0) -> tuple[bool, str]:
    try:
        res = subprocess.run(
            ["powershell", "-NoProfile", "-Command", cmd],
            capture_output=True,
            text=True,
            timeout=timeout,
        )
        return res.returncode == 0, (res.stdout or res.stderr or "").strip()
    except Exception as exc:
        return False, str(exc)


def _get_mac_telemetry() -> dict[str, Any]:
    """Cross-platform host telemetry (macOS, Windows, Linux)."""
    battery_pct = -1
    charging = True
    cpu_load = 0.0
    vol_pct = 50
    muted = False
    front_app = _OS_NAME

    if _OS_NAME == "Darwin":
        charging = False
        try:
            pm = subprocess.run(["pmset", "-g", "batt"], capture_output=True, text=True, timeout=2.0).stdout
            m = re.search(r"(\d+)%", pm)
            if m:
                battery_pct = int(m.group(1))
            charging = ("AC Power" in pm) or ("charging;" in pm) or ("charged;" in pm)
        except Exception:
            pass
        try:
            cpu_load = round(os.getloadavg()[0], 2)
        except Exception:
            pass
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
        ok_a, out_a = _run_osascript(
            'tell application "System Events" to get name of first application process whose frontmost is true',
            timeout=2.0,
        )
        front_app = out_a if ok_a and out_a else "macOS"
    elif _OS_NAME == "Windows":
        front_app = socket.gethostname() or "Windows"
        ok_cpu, out_cpu = _run_powershell("(Get-CimInstance Win32_Processor | Measure-Object -Property LoadPercentage -Average).Average", timeout=3.0)
        if ok_cpu and out_cpu:
            try:
                cpu_load = round(float(out_cpu) / 100.0, 2)
            except Exception:
                pass
        ok_b, out_b = _run_powershell("$b=Get-CimInstance Win32_Battery; if($b){''+$b.EstimatedChargeRemaining+','+$b.BatteryStatus}", timeout=3.0)
        if ok_b and "," in out_b:
            try:
                bp, bs = out_b.split(",", 1)
                battery_pct = int(bp.strip())
                charging = bs.strip() in ("2", "6", "7", "8", "9")
            except Exception:
                pass
    else:
        front_app = socket.gethostname() or "Linux"
        try:
            cpu_load = round(os.getloadavg()[0], 2)
        except Exception:
            pass
        for cap in Path("/sys/class/power_supply").glob("BAT*/capacity"):
            try:
                battery_pct = int(cap.read_text().strip())
                st = (cap.parent / "status").read_text().strip().lower()
                charging = st in ("charging", "full")
                break
            except Exception:
                pass

    return {
        "type": "mac_telemetry",
        "host_os": _OS_NAME,
        "hostname": socket.gethostname(),
        "battery_pct": battery_pct,
        "charging": charging,
        "cpu_load": cpu_load,
        "volume_pct": vol_pct,
        "muted": muted,
        "front_app": front_app,
        "time": datetime.datetime.now().strftime("%I:%M %p").lstrip("0"),
    }


def _execute_mac_action(name: str, arg: str = "") -> dict[str, Any]:
    name = (name or "").strip().lower()
    arg = (arg or "").strip()

    if name == "open_app" and arg:
        if _OS_NAME == "Darwin":
            res = subprocess.run(["open", "-a", arg], capture_output=True, text=True)
            ok, err = res.returncode == 0, res.stderr.strip()
        elif _OS_NAME == "Windows":
            ok, err = _run_powershell(f'Start-Process "{arg}"')
        else:
            res = subprocess.run(["xdg-open", arg], capture_output=True, text=True)
            ok, err = res.returncode == 0, res.stderr.strip()
        return {
            "ok": ok,
            "title": f"Opened {arg}" if ok else f"Could not open {arg}",
            "detail": f"Launched {arg} on {socket.gethostname()}" if ok else (err or "App not found"),
            "reply": f"Opening {arg} now." if ok else f"I couldn't find an app named {arg}.",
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
            return {"ok": True, "title": "Saved Voice Note", "detail": arg[:60], "reply": "Got it, I saved that note on your MacBook.", "gesture": "offer", "emotion": "happy"}
        except Exception as exc:
            return {"ok": False, "title": "Note Failed", "detail": str(exc), "reply": "I couldn't write that note right now.", "gesture": "wave", "emotion": "curious"}

    if name == "web_search" and arg:
        url = arg if arg.startswith("http") else f"https://www.google.com/search?q={urllib.parse.quote_plus(arg)}"
        if _OS_NAME == "Darwin":
            ok = subprocess.run(["open", url], capture_output=True, text=True).returncode == 0
        else:
            ok = webbrowser.open(url)
        return {"ok": ok, "title": "Opened Browser", "detail": arg[:60], "reply": f"Pulled up {arg} on your computer.", "gesture": "offer", "emotion": "happy"}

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
    """Instant (<150ms) deterministic voice action router for MacBook & Fold 8 commands."""
    raw = text.strip()
    low = raw.lower()

    m_soul = re.match(r"^(?:evolve(?: your)? soul|remember in your soul|learn this trait)\s*[:,-]?\s*(.+)$", raw, flags=re.IGNORECASE)
    if m_soul:
        trait = m_soul.group(1).strip()
        _append_soul_growth(trait)
        return {
            "reply": "Got it—I've woven that into my Soul file so I'll remember and grow with it.",
            "gesture": "offer",
            "emotion": "happy",
            "action_title": "Soul Evolved",
            "action_detail": trait[:60],
        }

    if re.search(r"\b(clear memory|forget our chat|reset memory)\b", low):
        return {"mac_action": ("clear_memory", "")}

    if re.search(r"\b(deep work|focus macro|start deep work|focus session)\b", low):
        return {
            "holo_action": {"cmd": "start_focus_macro"},
            "reply": "Starting deep work mode on your Fold: 25-minute timer, cozy lighting, and calm focus audio.",
            "gesture": "offer",
            "emotion": "calm",
            "action_title": "Deep Work Active",
            "action_detail": "25m Focus + Night Light",
        }

    skin_map = {
        "natural skin": ("natural", "Natural"),
        "realistic skin": ("natural", "Natural"),
        "androidy skin": ("androidy", "Androidy"),
        "toy skin": ("androidy", "Androidy"),
        "abstract skin": ("abstract", "Art"),
        "art skin": ("abstract", "Art"),
        "holo skin": ("holo", "Holo"),
        "hologram skin": ("holo", "Holo"),
    }
    for phrase, (skin_id, label) in skin_map.items():
        if re.search(rf"\b{re.escape(phrase)}\b", low):
            return {
                "holo_action": {"cmd": "set_skin_style", "style": skin_id},
                "reply": f"Switching model finish to {label}.",
                "gesture": "appear",
                "emotion": "happy",
                "action_title": f"Skin → {label}",
                "action_detail": "Material finish updated",
            }

    theme_map = {
        "pure black": ("pure_black", "Pure Black"),
        "black mode": ("pure_black", "Pure Black"),
        "black background": ("pure_black", "Pure Black"),
        "oled black": ("pure_black", "Pure Black"),
        "stealth black": ("pure_black", "Pure Black"),
        "cyber dock": ("cyber_dock", "Cyber Dock"),
        "zen garden": ("zen_garden", "Zen Garden"),
        "cozy lamp": ("cozy_lamp", "Cozy Lamp"),
        "starfield": ("starfield", "Starfield"),
        "space": ("starfield", "Starfield"),
    }
    for phrase, (theme_id, label) in theme_map.items():
        if re.search(rf"\b{re.escape(phrase)}\b", low):
            return {
                "holo_action": {"cmd": "set_theme", "theme": theme_id},
                "reply": f"Switching the stage to {label}.",
                "gesture": "offer",
                "emotion": "happy",
                "action_title": f"Theme → {label}",
                "action_detail": "3D lighting & skybox updated",
            }

    body_map = {
        "chibi": ("chibi", "Chibi"),
        "adult": ("adult", "Adult"),
        "boxy": ("boxy", "Boxy"),
    }
    for phrase, (body_id, label) in body_map.items():
        if re.search(rf"\b({re.escape(phrase)}\s+(?:mode|style|body|profile)|switch to {re.escape(phrase)})\b", low):
            return {
                "holo_action": {"cmd": "set_body_style", "style": body_id},
                "reply": f"Switching body profile to {label}.",
                "gesture": "appear",
                "emotion": "happy",
                "action_title": f"Body → {label}",
                "action_detail": "3D silhouette updated",
            }

    if re.search(r"\b(natural mode|natural movement|natural gait)\b", low):
        return {
            "holo_action": {"cmd": "set_motion_style", "style": "natural"},
            "reply": "Switching to smooth natural movement.",
            "gesture": "offer",
            "emotion": "calm",
            "action_title": "Motion → Natural",
            "action_detail": "Granular articulated gait",
        }
    if re.search(r"\b(robot mode|bobble mode|robotic movement)\b", low):
        return {
            "holo_action": {"cmd": "set_motion_style", "style": "robot"},
            "reply": "Switching to classic robot bobble mode!",
            "gesture": "cheer",
            "emotion": "excited",
            "action_title": "Motion → Robot",
            "action_detail": "Playful classic bobble",
        }
    if re.search(r"\bbattery saver\s+(on|enable)\b", low):
        return {
            "holo_action": {"cmd": "set_battery_saver", "enabled": True},
            "reply": "Turning battery saver on with adaptive frame pacing.",
            "gesture": "offer",
            "emotion": "calm",
            "action_title": "Battery Saver → On",
            "action_detail": "Adaptive 24-30 FPS pacing",
        }
    if re.search(r"\bbattery saver\s+(off|disable)\b", low):
        return {
            "holo_action": {"cmd": "set_battery_saver", "enabled": False},
            "reply": "Turning battery saver off for full frame rate.",
            "gesture": "cheer",
            "emotion": "happy",
            "action_title": "Battery Saver → Off",
            "action_detail": "Full frame rate restored",
        }

    if re.search(r"\b(flip a coin|coin flip|heads or tails)\b", low):
        return {
            "holo_action": {"cmd": "roll_die", "sides": 2},
            "reply": "Flipping a holographic coin!",
            "gesture": "cheer",
            "emotion": "excited",
            "action_title": "Holo-Coin Flip",
            "action_detail": "Tossing 3D coin on stage",
        }
    m_die = re.search(r"\b(roll\s+(?:a\s+)?(?:d(\d+)|die|dice))\b", low)
    if m_die:
        sides = int(m_die.group(2)) if m_die.group(2) else 6
        sides = max(2, min(100, sides))
        return {
            "holo_action": {"cmd": "roll_die", "sides": sides},
            "reply": f"Rolling a d{sides} across the stage!",
            "gesture": "cheer",
            "emotion": "excited",
            "action_title": f"Rolling d{sides}",
            "action_detail": "3D Holo-Die launched",
        }

    ambient_map = {
        "soft rain": ("rain", "Soft Rain"),
        "rain sound": ("rain", "Soft Rain"),
        "warm hearth": ("warm_hum", "Warm Hearth"),
        "fireplace": ("warm_hum", "Warm Hearth"),
        "focus drone": ("lofi_drone", "Focus Drone"),
        "ambient off": ("off", "Off"),
        "stop ambient": ("off", "Off"),
    }
    for phrase, (amb_id, label) in ambient_map.items():
        if re.search(rf"\b{re.escape(phrase)}\b", low):
            return {
                "holo_action": {"cmd": "set_ambient", "sound": amb_id},
                "reply": f"Setting ambient audio to {label}.",
                "gesture": "offer",
                "emotion": "calm",
                "action_title": f"Ambient → {label}",
                "action_detail": "Procedural soundscape updated",
            }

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

    if re.search(r"\b(pause|play|resume)\s*(music|spotify|song|track|playback)?\b", low) and len(low.split()) <= 4:
        return {"mac_action": ("media", "play_pause")}
    if re.search(r"\b(next track|skip song|next song|skip track)\b", low):
        return {"mac_action": ("media", "next")}
    if re.search(r"\b(previous track|previous song|last song|go back a song)\b", low):
        return {"mac_action": ("media", "previous")}

    m_open = re.match(r"^(?:hey\s+\w+\s+)?(?:open|launch|start)\s+([a-z0-9 .+-]+)$", low)
    if m_open:
        app_name = m_open.group(1).strip().title()
        aliases = {"Youtube": "Safari", "Vs Code": "Visual Studio Code", "Vscode": "Visual Studio Code", "Lm Studio": "LM Studio"}
        app_name = aliases.get(app_name, app_name)
        return {"mac_action": ("open_app", app_name)}

    m_note = re.match(r"^(?:take a note|note that|save a note|remind me)\s*[:,-]?\s*(.+)$", raw, flags=re.IGNORECASE)
    if m_note:
        return {"mac_action": ("quick_note", m_note.group(1).strip())}

    m_search = re.match(r"^(?:search|google|look up)\s+(.+?)(?:\s+on\s+(?:my\s+)?mac(?:book)?)?$", raw, flags=re.IGNORECASE)
    if m_search:
        return {"mac_action": ("web_search", m_search.group(1).strip())}

    if re.search(r"\b(dark mode|light mode|toggle appearance)\b", low):
        return {"mac_action": ("dark_mode", "toggle")}
    if re.search(r"\b(macbook status|mac status|battery|how is my mac|how's my mac)\b", low):
        return {"mac_action": ("mac_status", "")}

    for cast in ("pim", "juni", "mossy", "odette", "cosmo", "tuck", "kumo", "lumen", "kairo", "nyx", "sola", "vex", "orion", "pika", "buddy", "aura", "prism", "atlas", "mochi", "zeph"):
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


def _http_post_json(url: str, body: dict[str, Any], timeout: float = 20.0) -> dict[str, Any]:
    data = json.dumps(body).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=data,
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return json.loads(resp.read().decode("utf-8"))


def _stage_pending_action(act_name: str, act_arg: str, source: str, reason: str) -> dict[str, Any]:
    global _pending_mac_action
    desc = _describe_mac_action(act_name, act_arg)
    _pending_mac_action = {
        "name": act_name,
        "arg": act_arg,
        "description": desc,
        "proposed_at": datetime.datetime.now(datetime.timezone.utc).timestamp(),
        "source": source,
        "reason": reason,
    }
    _audit_log(
        "companion",
        "action_proposed",
        {"name": act_name, "arg": act_arg, "description": desc, "source": source},
        approved=None,
        reason=reason,
    )
    return {
        "reply": f"Before I do that, should I {desc}? Say yes to confirm or cancel.",
        "gesture": "listen",
        "emotion": "curious",
        "action_title": "Confirm Action",
        "action_detail": desc[:64],
        "action_ok": True,
    }


async def _query_ai(user_text: str, backend: str) -> dict[str, Any]:
    global _pending_mac_action
    now_ts = datetime.datetime.now(datetime.timezone.utc).timestamp()
    low = user_text.strip().lower()

    if _pending_mac_action is not None:
        age = now_ts - float(_pending_mac_action.get("proposed_at", 0.0))
        if age > _PENDING_ACTION_TTL_SEC:
            _audit_log("daemon", "action_expired", _pending_mac_action, approved=False, reason="Confirmation window expired")
            _pending_mac_action = None
        elif re.match(r"^(yes|yeah|yep|yup|sure|confirm|approved|approve|go ahead|do it|proceed|please do|ok(?:ay)?(?:\s+do it)?)[.!]?$", low):
            pending = _pending_mac_action
            _pending_mac_action = None
            _audit_log("user", "action_confirmed", pending, approved=True, reason="Explicit voice confirmation")
            if pending["name"] == "clear_memory":
                _chat_history.clear()
                _audit_log("companion", "memory_cleared", {"history_turns": 0}, approved=True, reason="User confirmed memory clear")
                return {
                    "reply": "Done—I cleared our conversation memory.",
                    "gesture": "wave",
                    "emotion": "calm",
                    "action_title": "Memory Cleared",
                    "action_detail": "Confirmed by user",
                    "action_ok": True,
                }
            res = await asyncio.to_thread(_execute_mac_action, pending["name"], pending["arg"])
            _audit_log("companion", "action_executed", {"name": pending["name"], "arg": pending["arg"], "ok": res["ok"], "title": res["title"]}, approved=True, reason="User confirmed action")
            return {
                "reply": res["reply"],
                "gesture": res["gesture"],
                "emotion": res["emotion"],
                "action_title": res["title"],
                "action_detail": res["detail"],
                "action_ok": res["ok"],
            }
        elif re.match(r"^(no|nope|nah|cancel|stop|never\s*mind|don't|do not|abort|skip)[.!]?$", low):
            pending = _pending_mac_action
            _pending_mac_action = None
            _audit_log("user", "action_cancelled", pending, approved=False, reason="User declined confirmation")
            return {
                "reply": "Cancelled—I didn't run that action.",
                "gesture": "wave",
                "emotion": "calm",
                "action_title": "Action Cancelled",
                "action_detail": pending["description"][:60],
                "action_ok": True,
            }
        else:
            _audit_log("daemon", "action_superseded", _pending_mac_action, approved=False, reason="New unrelated user turn")
            _pending_mac_action = None

    fast = _fast_path_voice_router(user_text)
    if fast is not None:
        if "mac_action" in fast:
            act_name, act_arg = fast["mac_action"]
            if act_name in _READ_ONLY_MAC_ACTIONS:
                res = await asyncio.to_thread(_execute_mac_action, act_name, act_arg)
                _audit_log("companion", "read_only_action", {"name": act_name, "arg": act_arg, "ok": res["ok"]}, approved=True, reason="Read-only telemetry check")
                return {
                    "reply": res["reply"],
                    "gesture": res["gesture"],
                    "emotion": res["emotion"],
                    "action_title": res["title"],
                    "action_detail": res["detail"],
                    "action_ok": res["ok"],
                }
            return _stage_pending_action(act_name, act_arg, source="fast_path_voice", reason=f"Voice command: {user_text[:80]}")
        _audit_log("companion", "holo_fast_action", {"user_text": user_text[:120], "holo_action": fast.get("holo_action")}, approved=True, reason="Direct on-stage visual change")
        return {
            "reply": fast["reply"],
            "gesture": fast["gesture"],
            "emotion": fast["emotion"],
            "holo_action": fast.get("holo_action"),
            "action_title": fast.get("action_title", ""),
            "action_detail": fast.get("action_detail", ""),
            "action_ok": True,
        }

    soul_ctx = await asyncio.to_thread(_load_soul_context, True)
    notes_ctx = await asyncio.to_thread(_recent_notes_context, 5)
    sys_prompt = SYSTEM_PROMPT + soul_ctx + notes_ctx
    recent_msgs = _chat_history[-(2 * _MAX_HISTORY_TURNS):]

    try:
        if backend == "gemini_api" and GEMINI_API_KEY:
            url = f"https://generativelanguage.googleapis.com/v1beta/models/{GEMINI_MODEL}:generateContent?key={GEMINI_API_KEY}"
            transcript_ctx = "\n".join(
                f"{'User' if m['role'] == 'user' else 'Assistant'}: {m['content']}" for m in recent_msgs
            )
            prompt = f"{sys_prompt}\n{transcript_ctx}\nUser: {user_text}" if transcript_ctx else f"{sys_prompt}\nUser: {user_text}"
            body = {
                "contents": [{"parts": [{"text": prompt}]}],
                "generationConfig": {"responseMimeType": "application/json"},
            }
            resp_json = await asyncio.to_thread(_http_post_json, url, body, 20.0)
            raw = resp_json["candidates"][0]["content"]["parts"][0]["text"]
        else:
            messages = [{"role": "system", "content": sys_prompt}] + recent_msgs + [{"role": "user", "content": user_text}]
            body = {
                "model": LOCAL_LLM_MODEL,
                "messages": messages,
                "temperature": 0.7,
            }
            resp_json = await asyncio.to_thread(_http_post_json, LOCAL_LLM_URL, body, 20.0)
            raw = resp_json["choices"][0]["message"]["content"]

        parsed = _extract_json_block(raw)
        reply_text = str(parsed.get("reply", raw))
        growth_note = parsed.get("soul_growth")
        if isinstance(growth_note, str) and growth_note.strip():
            added = await asyncio.to_thread(_append_soul_growth, growth_note)
            if added:
                _audit_log("companion", "soul_evolved", {"note": growth_note.strip()}, approved=True, reason="Learned preference from conversation")
        _chat_history.append({"role": "user", "content": user_text})
        _chat_history.append({"role": "assistant", "content": reply_text})
        if len(_chat_history) > 2 * _MAX_HISTORY_TURNS:
            del _chat_history[:-2 * _MAX_HISTORY_TURNS]

        out: dict[str, Any] = {
            "reply": reply_text,
            "gesture": str(parsed.get("gesture", "wave")),
            "emotion": str(parsed.get("emotion", "happy")),
        }
        mac_act = parsed.get("mac_action")
        if isinstance(mac_act, dict) and mac_act.get("name"):
            act_name = str(mac_act["name"])
            act_arg = str(mac_act.get("arg", ""))
            if act_name.strip().lower() in _READ_ONLY_MAC_ACTIONS:
                res = await asyncio.to_thread(_execute_mac_action, act_name, act_arg)
                _audit_log("companion", "read_only_action", {"name": act_name, "arg": act_arg, "ok": res["ok"]}, approved=True, reason="Read-only telemetry check")
                out["action_title"] = res["title"]
                out["action_detail"] = res["detail"]
                out["action_ok"] = res["ok"]
            else:
                staged = _stage_pending_action(act_name, act_arg, source=backend, reason=f"LLM proposed action for: {user_text[:80]}")
                out["reply"] = staged["reply"]
                out["gesture"] = staged["gesture"]
                out["emotion"] = staged["emotion"]
                out["action_title"] = staged["action_title"]
                out["action_detail"] = staged["action_detail"]
                out["action_ok"] = True
        holo_act = parsed.get("holo_action")
        if isinstance(holo_act, dict) and holo_act.get("cmd"):
            out["holo_action"] = holo_act
        _audit_log("companion", "voice_turn", {"backend": backend, "user_text": user_text[:140], "reply": out["reply"][:140], "holo_action": holo_act}, approved=True, reason="Voice reply completed")
        return out
    except Exception as exc:
        _audit_log("daemon", "ai_backend_error", {"backend": backend, "error": type(exc).__name__}, approved=None, reason="LLM backend unreachable")
        return {
            "reply": f"I heard you, though my MacBook AI backend wasn't reachable ({type(exc).__name__}).",
            "gesture": "wave",
            "emotion": "curious",
        }


async def _telemetry_pusher(websocket: _StdlibWebSocket) -> None:
    global _low_batt_notified
    try:
        while not websocket.closed:
            telem = await asyncio.to_thread(_get_mac_telemetry)
            await websocket.send(json.dumps(telem))
            batt = telem.get("battery_pct", -1)
            charging = telem.get("charging", False)
            if 0 <= batt <= 15 and not charging and not _low_batt_notified:
                _low_batt_notified = True
                await websocket.send(json.dumps({"cmd": "spawn_lantern"}))
                await websocket.send(json.dumps({
                    "cmd": "speak_reply",
                    "reply": f"Heads up, your MacBook battery is at {batt} percent.",
                    "gesture": "wave",
                    "emotion": "curious",
                    "action_title": f"Low MacBook Battery ({batt}%)",
                    "action_detail": "Plug in charger soon",
                    "action_ok": False,
                }))
            elif charging or batt >= 20:
                _low_batt_notified = False
            await asyncio.sleep(5.0)
    except Exception:
        pass


async def _ws_handler(websocket: _StdlibWebSocket) -> None:
    global _active_ws, _last_state, _last_screen_report, _last_logged_state_sig
    _active_ws = websocket
    _audit_log("fold8", "ws_connected", {"host": socket.gethostname()}, approved=True, reason="Galaxy Z Fold 8 WebSocket connected")
    try:
        prof = await asyncio.to_thread(_load_calibration_profile)
        if prof.get("auto_apply") and any(prof.get(k) is not None for k in ("screen_width_m", "screen_height_m", "calibration_offset", "neutral_eye_z_m")):
            await websocket.send(json.dumps({
                "cmd": "set_calibration_profile",
                "screen_width_m": prof.get("screen_width_m"),
                "screen_height_m": prof.get("screen_height_m"),
                "calibration_offset": prof.get("calibration_offset"),
                "neutral_eye_z_m": prof.get("neutral_eye_z_m"),
            }))
    except Exception:
        pass
    telem_task = asyncio.create_task(_telemetry_pusher(websocket))
    try:
        while True:
            raw = await websocket.recv_text()
            if raw is None:
                break
            msg = json.loads(raw)
            mtype = msg.get("type")
            if mtype == "state":
                _last_state = msg
                sig = (
                    msg.get("actor"),
                    msg.get("body_style"),
                    msg.get("skin_style"),
                    msg.get("motion_style"),
                    msg.get("theme"),
                    msg.get("mode"),
                    msg.get("battery_saver"),
                    msg.get("dance"),
                )
                if sig != _last_logged_state_sig:
                    _last_logged_state_sig = sig
                    _audit_log("fold8", "state_changed", {
                        "actor": msg.get("actor"),
                        "body_style": msg.get("body_style"),
                        "skin_style": msg.get("skin_style"),
                        "motion_style": msg.get("motion_style"),
                        "theme": msg.get("theme"),
                        "mode": msg.get("mode"),
                        "battery_saver": msg.get("battery_saver"),
                        "dance": msg.get("dance"),
                    }, approved=True, reason="Fold 8 active stage state updated")
            elif mtype == "screen_report":
                res = await asyncio.to_thread(_record_screen_report, msg, "websocket")
                await websocket.send(json.dumps({
                    "cmd": "calibration_ack",
                    "ok": True,
                    "summary": res.get("summary", "Saved"),
                    "posture": res.get("posture", ""),
                }))
            elif mtype == "mac_action":
                res = await asyncio.to_thread(_execute_mac_action, msg.get("name", ""), msg.get("arg", ""))
                _audit_log("user", "ui_mac_action", {"name": msg.get("name", ""), "arg": msg.get("arg", ""), "ok": res["ok"]}, approved=True, reason="Direct button tap in Fold 8 HUD")
                await websocket.send(json.dumps({
                    "cmd": "action_result",
                    "action_title": res["title"],
                    "action_detail": res["detail"],
                    "action_ok": res["ok"],
                }))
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
        _audit_log("fold8", "ws_disconnected", {}, approved=None, reason="Fold 8 WebSocket closed")


async def _send_cmd(payload: dict[str, Any], timeout: float = 4.0) -> dict[str, Any]:
    if _active_ws is None or _active_ws.closed:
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
    """Return active actor, .glb clip list, stage mode, theme, ambient sound, voice source, hinge angle, and viewer count."""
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
def clear_memory() -> dict[str, Any]:
    """Clear the rolling HoloDroned conversation memory."""
    _chat_history.clear()
    return {"ok": True, "history_turns": 0}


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
def set_theme(theme: str = "pure_black") -> dict[str, Any]:
    """Switch 3D stage theme: pure_black, cyber_dock, zen_garden, cozy_lamp, or starfield."""
    return _call_bridge({"cmd": "set_theme", "theme": theme})


@mcp.tool()
def set_body_style(style: str = "chibi") -> dict[str, Any]:
    """Switch character silhouette profile: chibi (slender stylized), adult (tall slender), or boxy (classic)."""
    return _call_bridge({"cmd": "set_body_style", "style": style})


@mcp.tool()
def set_skin_style(style: str = "holo") -> dict[str, Any]:
    """Switch character material/skin finish: holo, natural, androidy, or abstract."""
    return _call_bridge({"cmd": "set_skin_style", "style": style})


@mcp.tool()
def get_audit_log(limit: int = 50) -> dict[str, Any]:
    """Return recent timestamped audit log entries (who did what, why, and approval status) for multi-agent handoff."""
    entries = _read_audit_log(limit)
    return {"ok": True, "count": len(entries), "file": str(AUDIT_LOG_FILE), "entries": entries}


@mcp.tool()
def set_motion_style(style: str = "natural") -> dict[str, Any]:
    """Switch character gait & motion feel: natural (granular articulated) or robot (classic bobble)."""
    return _call_bridge({"cmd": "set_motion_style", "style": style})


@mcp.tool()
def set_battery_saver(enabled: bool = True) -> dict[str, Any]:
    """Toggle adaptive FPS battery-saver pacing (24-30 FPS idle/active) on the Fold 8."""
    return _call_bridge({"cmd": "set_battery_saver", "enabled": enabled})


@mcp.tool()
def get_screen_calibration() -> dict[str, Any]:
    """Request a live Z Fold 8 screen/3D calibration report (or return the last saved report)."""
    live = _call_bridge({"cmd": "get_screen_report"})
    if "error" not in live:
        _record_screen_report(live, "mcp_poll")
        return live
    if _last_screen_report:
        return _last_screen_report
    if SCREEN_REPORT_FILE.exists():
        try:
            return json.loads(SCREEN_REPORT_FILE.read_text(encoding="utf-8"))
        except Exception:
            pass
    return live


@mcp.tool()
def get_calibration_profile() -> dict[str, Any]:
    """Return saved calibration_profile.json and per-posture Fold 8 screen reports."""
    prof = _load_calibration_profile()
    by_posture = {}
    if SCREEN_REPORTS_BY_POSTURE_FILE.exists():
        try:
            by_posture = json.loads(SCREEN_REPORTS_BY_POSTURE_FILE.read_text(encoding="utf-8"))
        except Exception:
            by_posture = {}
    return {"ok": True, "file": str(CALIBRATION_PROFILE_FILE), "profile": prof, "by_posture": by_posture}


@mcp.tool()
def apply_calibration_profile(
    screen_width_m: Optional[float] = None,
    screen_height_m: Optional[float] = None,
    calibration_offset: Optional[float] = None,
    neutral_eye_z_m: Optional[float] = None,
    auto_apply: bool = True,
) -> dict[str, Any]:
    """Save physical screen/hinge calibration overrides to calibration_profile.json and push them live to the Fold 8."""
    prof = _load_calibration_profile()
    prof["screen_width_m"] = screen_width_m
    prof["screen_height_m"] = screen_height_m
    prof["calibration_offset"] = calibration_offset
    prof["neutral_eye_z_m"] = neutral_eye_z_m
    prof["auto_apply"] = bool(auto_apply)
    prof["updated_at"] = datetime.datetime.now(datetime.timezone.utc).astimezone().isoformat(timespec="seconds")
    CALIBRATION_PROFILE_FILE.write_text(json.dumps(prof, indent=2), encoding="utf-8")
    _audit_log("mcp", "calibration_profile_applied", prof, approved=True, reason="Updated active Fold 8 calibration profile")
    live = _call_bridge({
        "cmd": "set_calibration_profile",
        "screen_width_m": screen_width_m,
        "screen_height_m": screen_height_m,
        "calibration_offset": calibration_offset,
        "neutral_eye_z_m": neutral_eye_z_m,
    })
    return {"ok": True, "profile": prof, "device_response": live}


@mcp.tool()
def get_latest_apk_info() -> dict[str, Any]:
    """Return metadata for the newest HoloDroned APK staged for LAN/Tailscale OTA updates."""
    info = _find_latest_apk()
    info.pop("_path", None)
    return info


@mcp.tool()
def publish_apk_update(apk_path: str, version_name: str = "", version_code: int = 0, changelog: str = "") -> dict[str, Any]:
    """Stage an APK into updates/ with manifest metadata so the Fold 8 can self-update over LAN or Tailscale."""
    import shutil
    src = Path(apk_path).expanduser().resolve()
    if not src.exists() or not src.is_file():
        return {"ok": False, "error": f"APK not found: {src}"}
    UPDATES_DIR.mkdir(parents=True, exist_ok=True)
    dst = UPDATES_DIR / src.name
    if src != dst:
        shutil.copy2(src, dst)
    v_name, v_code = _parse_apk_version(dst.name)
    manifest = {
        "filename": dst.name,
        "version_name": version_name or v_name,
        "version_code": version_code or v_code,
        "changelog": changelog,
        "sha256": _sha256_file(dst),
    }
    (UPDATES_DIR / "latest.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")
    return {"ok": True, **manifest, "updates_dir": str(UPDATES_DIR)}


@mcp.tool()
def get_soul_profile() -> dict[str, Any]:
    """Read the living SOUL.md companion personality & learned traits file."""
    return {"ok": SOUL_FILE.exists(), "file": str(SOUL_FILE), "content": _load_soul_context(False)}


@mcp.tool()
def evolve_soul(trait_note: str) -> dict[str, Any]:
    """Append a new learned preference, trait, or memory to SOUL.md so the companion evolves over time."""
    added = _append_soul_growth(trait_note)
    return {"ok": True, "added": added, "file": str(SOUL_FILE)}


@mcp.tool()
def set_ambient(sound: str = "off") -> dict[str, Any]:
    """Set procedural ambient soundscape: off, rain, warm_hum, or lofi_drone."""
    return _call_bridge({"cmd": "set_ambient", "sound": sound})


@mcp.tool()
def start_focus_macro() -> dict[str, Any]:
    """Start Deep Work focus macro on Fold 8 (Focus mode + Night Light + 25m timer + Focus Drone)."""
    return _call_bridge({"cmd": "start_focus_macro"})


@mcp.tool()
def roll_die(sides: int = 6) -> dict[str, Any]:
    """Roll an interactive bouncing 3D Holo-Die (e.g. 6, 20, or 2 for coin flip) on the Fold 8."""
    return _call_bridge({"cmd": "roll_die", "sides": sides})


@mcp.tool()
def set_cast(name: str = "pim") -> dict[str, Any]:
    """Switch procedural character: pim, juni, mossy, odette, cosmo, tuck, kumo, lumen, kairo, nyx, sola, vex, orion, pika, buddy, aura, prism, atlas, mochi, or zeph."""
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
        server = await asyncio.start_server(_accept_websocket, WS_HOST, WS_PORT)
        async with server:
            await server.serve_forever()

    asyncio.set_event_loop(loop)
    loop.run_until_complete(runner())


if __name__ == "__main__":
    import sys
    if "--daemon" in sys.argv:
        ips = _detect_host_ips()
        ts = ips.get("tailscale_ip") or ips.get("lan_ip") or "localhost"
        print(
            f"HoloDroned v9.4 Portable WS/OTA/Soul/Audit/Calibration/UI hub ({_OS_NAME}) listening on "
            f"ws://{WS_HOST}:{WS_PORT} (Tailscale/LAN: ws://{ts}:{WS_PORT}, UI on port {WS_PORT})",
            flush=True,
        )
        _start_ws_thread()
    else:
        threading.Thread(target=_start_ws_thread, daemon=True).start()
        mcp.run()
