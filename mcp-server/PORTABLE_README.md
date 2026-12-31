# HoloDroned v7.1 — Portable MCP & WebSocket Daemon

Copy this entire folder onto **any machine** (Windows Lenovo ThinkStation for Hermes, Linux server, or another MacBook). It requires **only Python 3.9+** in `--daemon` mode (zero `pip` packages needed) and binds `0.0.0.0:8765` so your Galaxy Z Fold 8 can connect over **Tailscale** or **LAN**.

## Quick Move to Your Hermes Machine
1. Copy the `HoloDronedMCP` folder (or `mcp-server/`) to your target machine.
2. *(Optional)* Copy `.env.example` to `.env` and set `LOCAL_LLM_MODEL` / `LOCAL_LLM_URL` or `HOLODRONED_WS_PORT`.
3. Launch:
   - **Windows (ThinkStation / Hermes)**: Double-click `start-windows.bat` (or run `python holodroned_mcp.py --daemon`). Allow TCP port `8765` in Windows Defender Firewall for Private/Tailscale networks.
   - **Linux / macOS**: Run `./start-unix.sh` (or `python3 holodroned_mcp.py --daemon`).
4. Note the Tailscale IP printed on startup (auto-detected via `tailscale ip -4`) and enter `ws://<that-tailscale-ip>:8765` in the HoloDroned app's **Voice** tab.

## Plugging Into Hermes (stdio MCP Mode)
Merge `hermes-mcp-config.json` into your Hermes MCP configuration, pointing `args` to the full path of `holodroned_mcp.py` (requires `pip install mcp` only when running in stdio MCP mode; `--daemon` mode needs zero packages).
