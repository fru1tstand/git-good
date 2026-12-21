# Git Good — Android Design Reviewer

Local zero-dependency **Snap & Annotate** inspector for rapid Android UI iteration, modeled after `design-prototype/index.html`.

## Quick Start

1. Install the debug build once so debug-only Compose `testTag` resource IDs and route tags are active:
   ```powershell
   .\gradlew.bat :app:installDebug
   ```
2. Start the reviewer server:
   ```powershell
   node tools/design-reviewer/server.mjs
   ```
3. Open `http://127.0.0.1:4173` in your browser.
4. Interact with Git Good on your phone (or via Antigravity's **Android Device Hub** pane), then press **`S`** (or click **Snap Screen**).
5. Hover any Compose component to inspect its `testTag`, and **right-click** to anchor a comment (`Ctrl+Enter` to save).
6. Hand off to your agent either by:
   - Telling the agent: *"Address `.design-review/feedback.json`"* (or `.design-review/feedback.md` — both are auto-synced alongside annotated PNG screenshots on every save),
   - Clicking **Copy Prompt to Paste in Chat** in the right drawer, or
   - Registering the zero-dependency stdio MCP server (`tools/design-reviewer/mcp-server.mjs`) in `~/.gemini/config/mcp_config.json`:
     ```json
     {
       "mcpServers": {
         "gitgood-design-reviewer": {
           "command": "node",
           "args": ["c:/Users/Kodlee/Workspaces/kodlee_indoors/git-good/tools/design-reviewer/mcp-server.mjs"]
         }
       }
     }
     ```
     This exposes `list_open_comments`, `get_snapshot_info`, and `mark_comment_resolved` directly to Antigravity.

## Shortcuts

- `S` — Snap current screen & layout tree
- `B` — Toggle all detected Compose element boxes
- `P` — Toggle floating `💬` comment pins
- `T` — Toggle Tap-Through mode (left-click screenshot to send `adb input tap` + re-snap)
- `F` — Toggle Feedback drawer

## Privacy

All captured screenshots, layout dumps, and `feedback.md` live inside gitignored `.design-review/` at the repository root and are never committed or shipped in APKs.
