@echo off
title HoloDroned v7.1 Portable MCP & WebSocket Daemon
cd /d "%~dp0"
echo Starting HoloDroned Portable Bridge (Windows / Hermes Host)...
python holodroned_mcp.py --daemon
pause
