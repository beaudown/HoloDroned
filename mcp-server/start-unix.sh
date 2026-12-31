#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
PY_BIN="${PYTHON_BIN:-$(command -v python3 || echo /opt/homebrew/bin/python3)}"
echo "Starting HoloDroned v7.1 Portable Bridge ($PY_BIN)..."
exec "$PY_BIN" holodroned_mcp.py --daemon
