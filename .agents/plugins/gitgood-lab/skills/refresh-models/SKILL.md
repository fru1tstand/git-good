---
name: refresh-models
description: >-
  Fetches the live Antigravity model catalog via swarm(action="models", all=true)
  and persists it to Git Good Lab via update_model_catalog, then stops immediately.
---

# Refresh Git Good Lab Model Catalog

Follow these 3 steps strictly without reading repository files, running builds, or spawning workers:

1. Call `swarm` with `action: "models"` and `all: true` to obtain the live `display_names` map (`modelId -> displayName`).
2. Call the `gitgood-lab` MCP tool `update_model_catalog` with `{ "models": <display_names> }`.
3. Reply with a 1-line confirmation stating how many models were saved and stop immediately.
