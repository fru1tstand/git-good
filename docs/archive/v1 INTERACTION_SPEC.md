> [!WARNING]
> **HISTORICAL / ARCHIVED v1 SPEC — DO NOT USE AS CURRENT SOURCE OF TRUTH.**
> Superseded by live code and active docs: [CODEBASE_MAP.md](../CODEBASE_MAP.md) · [DECISIONS.md](../DECISIONS.md) · [UI_CONTRACTS.md](../UI_CONTRACTS.md) · [DESIGN_TOKENS.md](../../design-prototype/DESIGN_TOKENS.md).

# Git Good — Interaction & Gesture Specification (`v1 INTERACTION_SPEC.md`)

> **Status:** v1.0 (MVP — Final)  
> **Companion to:** [v1 PRD.md](./v1%20PRD.md) · [v1 VISUAL_DESIGN.md](./v1%20VISUAL_DESIGN.md) · [v1 STRUCTURAL_UI_SPEC.md](./v1%20STRUCTURAL_UI_SPEC.md)  
> **Purpose:** Specifies concrete mobile gestures, press timings, floating footer mechanics, drag-to-merge superset behavior, and Bottom Scrim interactions for the Android client.

---

## 1. Headerless Active Workout Chrome & Navigation Escapes
* **Zero Top Header:** The Active Workout screen omits a top navigation bar to lock focus and maximize vertical screen height.
* **Android Edge Back-Swipe Guard:** Intercepts the system back gesture with a confirmation dialog: **`Pause & return to Hub? [Cancel | Pause & Exit]`** so horizontal row swipes never accidentally abort focus.
* **Pinned Floating Footer:**
  * Displays: **Active Workout Time**, **active Rest Timer countdown OR active Stopwatch**, and **Session Progress** (completed exercises / sets / reps).
  * **Tap Footer → Session Drawer:** Expands a compact drawer containing: **`0–10` Effort Slider** (recalculates future uncompleted rows only), **Stopwatch / Rest Timer controls (`-30s`, `+30s`, `Skip`)**, and **`Finish Workout Early`**.
  * **Reversible `DONE!` Morph:** Appears **only** when **all** planned sets in the Draft are completed (`total_set_rows_count ≥ 1` and `completed_set_rows_count == total_set_rows_count`); a **`DONE!`** button animates into view and squishes the floating footer. Adding an exercise/set or un-completing any row MUST smoothly reverse the squish and restore the standard footer. Tapping **`DONE!`** or **`Finish Workout`** immediately persists the raw workout (or appends a new segment to today's same-timezone Commit) as `PENDING_DEBRIEF` and opens the Post-Workout Debrief (XP & engine outputs finalize once when Debrief closes).
* **Jump-to-Current-Set Pill:** Whenever the active/current set scrolls outside the viewport, a floating pill appears immediately above the footer: **`Jump to current set`** (tap smooth-scrolls back to the active row).
* **Bottom Scroll Escape Hatch:** Below the always-present **`+ Add Exercise` shadow section**, scrolling to the bottom reveals **`Pause and go back`** and **`Finish Workout`** text links.

---

## 2. Sections, Drag-to-Merge Supersets & Completed-Row Resequencing
* **Reordering Sections:** Drag a section's grab handle (`[≡]`) or hold-drag the header; all rows across all sections collapse smoothly while dragging so only section titles reorder.
* **Drag-to-Merge Superset Groups:**
  * Dragging one section **onto another section** creates a **Merged Superset Group** with section titles pinned at the top.
  * Rows **riffle-insert** automatically (`A1 · B1 · A2 · B2 · A3 · B3`; uneven tails trail cleanly at the end: `A1 · B1 · A2 · B2 · A3 · B3 · A4`). Each row carries its exercise title.
  * Dragging any pinned section title **out** of the group extracts all rows belonging to that exercise back into a standalone section.
* **Completed Rows Lock & Auto-Resequence:**
  * Completed rows dim and lock into place.
  * Completing a set **out of order** automatically resequences it to the **bottom of the completed-sets block** above remaining planned sets (splitting a planned section cleanly into completed-above and planned-below if needed).

---

## 3. Set-Row Interaction Map & Accessibility Fallbacks
> **Mandatory Fallback Rule:** Because mobile gestures can conflict or collide with Android's edge-back gesture, **every swipe or long-press action MUST also be reachable via a visible `⋮` row overflow menu** (`Complete / Un-Complete`, `Edit Metrics`, `Attributes`, `Split L/R`, `Swap`, `Delete`).

| Action | Primary Gesture | Timing / Guardrail & Feedback |
| :--- | :--- | :--- |
| **Complete Set (As-Planned)** | **Press & Hold (`~150–200ms`)** on the right-edge achieved-value box (`[6]`) | Locks in completion at the planned value (preventing accidental brush-tap completions), fires PR burst (if PR), and **always triggers this exercise's Rest Timer on working sets** (including merged supersets; intentionally **does NOT fire** on `[W]` Warmup sets). No undo snackbar. |
| **Complete Set (Custom Actual Value)** | **Short Tap** on the right-edge achieved-value box (`[6]`) | Opens fast inline entry (custom large sweaty-thumb numpad + `±` equipment-increment steppers; accepts any non-negative integer reps, including `0` and `> 30`) to type actual achieved value; entering fewer reps than planned (or `0`) marks completed and auto-lights **`[F]` at most once per set** on eligible non-excluded working sets (respecting `[W]`/`[D]`/`RP`/`Finisher`/`Cut Short` exclusions; user can always manually toggle/override `[F]`, and once cleared, later edits never auto-re-set it). |
| **Un-Complete (Undo) Set** | **Press & Hold (`~150–200ms`)** on the completed recorded-metric box (`[6]`) | Exact same gesture as completing—toggles the row back to staged/unlocked state and reverses `DONE!` morph if active. **No undo snackbar.** |
| **Edit Any Metric Inline** | Tap `60 lb` or `6` on row | Reveals inline up/down arrows + numpad across all metrics on that row; tapping outside the row saves. The **Live Adjustment Layer** surfaces **1-tap suggestion chips** on upcoming staged rows (never silently overwriting). |
| **Toggle Set Attributes (`[W]` `[D]` `[F]` / `Finisher` / `RP`)** | Tap any inline `[W][D][F]` tag | Opens multi-select **Set Attributes popover** showing full-name explanations (`Warmup`, `Drop Set`, `Failure`, `Finisher`, `Rest-Pause`); tapping outside saves. |
| **Split / Unsplit `L/R` Asymmetric Row** | **Press & Hold (`~200ms`)** on the row's **reactive metric** + slide & release onto popped-up `Split / Unsplit L/R` pill | Expands/collapses row into paired `L / R` inputs (distinct from the right-edge achieved-value completion box). Also in `⋮` menu. |
| **Quick-Delete Set** | **Swipe Left** (starting inside card, away from screen edge) → **Tap `🗑`** | Two-step safe delete + 5s `Undo` snackbar (destructive action). Also in `⋮` menu. |
| **Swap / Replace Exercise** | **Swipe Right** (starting inside card) → **Tap `⇄`** | Launches Smart Swap flow; **`This Set Only`** vs. **`Remaining Sets`** chosen on the swap confirmation screen. Also in `⋮` menu. |
| **Reorder Row** | Vertical drag on `[≡]` grab handle | Reorders within its section or merged superset group (cannot drag an individual row out of a standalone section). |

---

## 4. Unified Slide-Up Exercise Bottom Scrim
* **Triggering:**
  * **Tap Exercise Header Text** → exercise header floats smoothly to the top of the screen (if inside a merged superset group, the staggered group animates/collapses to focus on just this single exercise's sets) and the Bottom Scrim rises to meet the bottom edge of the header.
  * **Tap `+ Add Exercise` shadow section** → opens Exercise Selector (Two-Path Discovery, `Show Hidden` chip, tap-hold or `⋮ → Hide`, `+ Add New Exercise` w/ Gemini AI); selecting an exercise slides it into the top header and raises the Scrim.
* **Inside the Scrim:**
  * **Header Bar:** Per-exercise **Rest Timer pill** (`[⏱ 90s]` — mid-workout edits write **only to the active Draft**, persisting back only via `"Update Workout Template"` on Debrief), collapsed **Station Badge** (opens Station / Ratio / Load Mode / Unit / Plate Calc sheet), and Setup Notes.
  * **Top Area (Set Builder):** Today's rows + full-width **Quick-Add pills** (`Warmup (1 set)`, `Warmup Ramp (×2–3)` on 1st exercise of a fresh major muscle; `Strength`, `Endurance`, `Last Set`), manual entry with live ghost suggestions + fatigue-adjusted `% Overload` delta (or `∞`), and `+ Add Set`.
  * **Lower Area (Merged Context, History & Stats):** Weight × Reps same-muscle projection graph, tap-to-copy Multi-Day History, Rep-Max PR table (`1RM–15RM`), Est. 1RM/Volume trend, Calibration Card, and Version History Sidebar *(exact internal layout left flexible for UI iteration)*.

---

## 5. Audio & Haptic Defaults (Rest Timer & Timers)
* Rest Timer fires **after every completed working set** (including Drop Sets, Rest-Pause, Finishers, and every member of a merged superset group, supporting non-alternating sequences like `A-A-B-B`), and intentionally **does NOT fire after `[W]` Warmup sets**.
* Alerts use Android's **Media audio channel** by default (automatically following phone media volume) paired with **vibrate**.
* Settings exposes toggles/sliders for: **Vibrate On/Off**, **Vibrate Pattern**, **Vibrate Intensity**, **Chime Sound**, and **Chime Volume**.
* All active Rest Timers and Stopwatches run inside an **Android Foreground Service** driven by a **monotonic clock** (`SystemClock.elapsedRealtime()`) so screen lock, process backgrounding, DST changes, or clock drift never corrupt countdowns.
