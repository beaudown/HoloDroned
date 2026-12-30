# HoloDroned MacBook MCP Server & AI Voice Hub

Runs on your MacBook Pro to keep your Galaxy Z Fold 8 lightweight:
- Exposes MCP tools to Gemini, Claude, or LM Studio.
- Receives spoken transcripts from HoloDroned and routes them to either:
  - **Local LM Studio / Ollama** (`LOCAL_LLM_URL`, default `http://localhost:1234/v1/chat/completions`), OR
  - **Gemini API** (`GEMINI_API_KEY` env var).
- Returns structured `{reply, gesture}` JSON so the 3D character speaks and animates in sync.
