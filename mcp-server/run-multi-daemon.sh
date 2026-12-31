#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PY_BIN="${PYTHON_BIN:-$(command -v python3 || echo /opt/homebrew/bin/python3)}"
OLLAMA_BIN="${OLLAMA_BIN:-$(command -v ollama || echo /opt/homebrew/opt/ollama/bin/ollama)}"

PIDS=()
cleanup() {
  echo "[multi-daemon] Stopping child daemons..."
  for pid in "${PIDS[@]:-}"; do
    kill -TERM "$pid" 2>/dev/null || true
  done
  wait 2>/dev/null || true
}
trap cleanup SIGTERM SIGINT EXIT

echo "[multi-daemon] Starting HoloDroned + Local Language Server stack..."

if ! nc -z 127.0.0.1 11434 >/dev/null 2>&1; then
  if [ -x "$OLLAMA_BIN" ]; then
    echo "[multi-daemon] Launching Ollama on 127.0.0.1:11434..."
    OLLAMA_HOST=127.0.0.1:11434 OLLAMA_KEEP_ALIVE=10m OLLAMA_MAX_LOADED_MODELS=1 \
      "$OLLAMA_BIN" serve >> /tmp/holodroned-ollama.log 2>&1 &
    PIDS+=($!)
    sleep 1
  else
    echo "[multi-daemon] Ollama binary not found; continuing with MCP/WS daemon only."
  fi
else
  echo "[multi-daemon] Ollama already listening on 127.0.0.1:11434."
fi

echo "[multi-daemon] Launching HoloDroned v7.1 Portable MCP/WS Daemon on 0.0.0.0:8765..."
"$PY_BIN" "$SCRIPT_DIR/holodroned_mcp.py" --daemon &
PIDS+=($!)

wait "${PIDS[-1]}"
