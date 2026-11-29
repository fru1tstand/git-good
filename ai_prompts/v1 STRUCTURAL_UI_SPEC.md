# Git Good — Structural UI Specification (`v1 STRUCTURAL_UI_SPEC.md`)

> **Status:** v1.0 (MVP — Final; Ready for Technical Planning)  
> **Source PRD:** [v1 PRD.md](./v1%20PRD.md)  
> **Companion Behavioral / Economic References:** [v1 INTERACTION_SPEC.md](./v1%20INTERACTION_SPEC.md) · [v1 XP_ECONOMY.md](./v1%20XP_ECONOMY.md) · [v1 VISUAL_DESIGN.md](./v1%20VISUAL_DESIGN.md) · [v1.1 PRD.md](./v1.1%20PRD.md)  
> **Audience:** Technical Planning Agent (API contracts, local database schemas, engine I/O boundaries, and decoupled parallel coding tasks)  
> **Scope Constraint:** Strictly structure, data, state, and latency behavior. Zero visual styling, colors, typography, layout aesthetics, or frontend framework/library prescriptions.

---

## 0. Global App Shell, Navigation Topology & Cross-Cutting State

### 0.1 Top-Level Navigation Spokes
The application is an offline-first, single-user Android client organized around **six navigation spokes** plus **one full-screen focus flow**:
* **Navigation Spokes:**
  1. **Today Hub** *(Root launch screen; zero onboarding gate)*
  2. **Branches & Templates Spoke** *(Manual builders + Local/Gemini planners)*
  3. **Data Lab & History Spoke** *(Analytics overview, muscle/exercise deep-dives, commit feed, retroactive logging, FitNotes import, recovery windows)*
  4. **Character Sheet Spoke** *(Athlete progression, 9-muscle skill grid, bodyweight log, achievements, XP ledger, quarterly rewinds)*
  5. **Exercise Library Spoke** *(Catalog, visibility, versioning, merge/consolidation, station presets)*
  6. **Settings Spoke** *(Units, week start, rest/audio, optional Age/Sex, backup/restore/export, Gemini credentials, Stick Figure Mode boolean)*
* **Full-Screen Focus Flow:**
  * **Active Workout Spoke** *(Headerless focus flow; intercepts system back navigation)*

### 0.2 Cross-Cutting Global State Stores
Every view reads from or subscribes to the following shared local state domains:
* **Active Workout Session State Machine:** `Idle | Draft | Active | Paused | Stale | Committed | Discarded` (at most 1 non-committed Draft exists at a time). **Note:** Debrief is NOT a resumable workout state—tapping `DONE!` or `Finish Workout` immediately persists the raw workout (`finalization_status = PENDING_DEBRIEF`, zero XP written yet) and opens Post-Workout Debrief. Finalization (Set Stimulus, Loads, Template Completion, Calibration, XP & Ledger, Levels, Update Template) executes **once and atomically when Debrief closes** (intentionally, or via Lazy Catch-Up after crash, or before starting a new workout).
* **Pending Lootbox Store:** Ordered list of **finalized** committed segments (`commit_id`, `segment_id`, `local_date`, `origin_type`, `xp_delta_total`) where `finalization_status == FINALIZED && lootbox_opened == false`, surfaced on Today Hub as a recovery entry point. `lootbox_opened` tracks **only** whether the reveal animation was viewed—it never gates inputs or XP.
* **Foreground Timer Service State:** Monotonic-clock (`elapsedRealtime` + UTC reboot checkpoints) tracking `elapsed_workout_ms`, `rest_remaining_ms` (or `null`), `stopwatch_ms`, `is_paused`, and `pending_pause_on_rest_zero`.
* **User Preferences Store:** `unit_system` (`IMPERIAL` default `lb`/`mi` | `METRIC` `kg`/`km`), `week_start_day` (default `MONDAY`), `default_rest_seconds`, audio/haptic settings, optional `age` & `sex`, `stick_figure_mode` (boolean), `active_branch_id` (nullable), editable 9-muscle Nonagon target shares $T_m$.
* **Time, Season & Lazy Catch-Up Context:** Current `local_date`, current timezone (`utc_offset_minutes` + IANA zone ID), `last_catchup_local_date`, current calendar quarter `season_id` (`YYYY-Q[1-4]`), unacknowledged `unviewed_rewind_season_id` (nullable), `pending_injury_checkin_ids[]`.
  * **Lazy Catch-Up Pass (App Open):** Whenever the app opens/foregrounds (and prior to any new workout start, commit, or analytics read), one deterministic catch-up pass runs in strict chronological order:
    1. **Finalize `PENDING_DEBRIEF` Segments First:** Any segment left `PENDING_DEBRIEF` after an accidental close/crash finalizes atomically using whatever Debrief inputs were persisted (fallbacks for unanswered fields), setting `finalization_status = FINALIZED` and leaving `lootbox_opened = false` (without popping up the Loot Chest on launch, so Today Hub surfaces `Pending Lootbox`), **strictly before** any daily/weekly/quarterly rollover for that segment's `local_date`. Unfinalized segments do NOT count toward Levels, Streak, Weekly Close, or Today Hub totals until finalized.
    2. **Missed Days, Weeks & Quarters (when `current_local_date > last_catchup_local_date`):** (a) applies active Recovery Windows (`Vacation` freezes decay, `Deload` holds `C_m` flat & decays `A_m`, auto-expires ended `Deload` windows, flags `14d` persistent `Injury` check-ins), (b) rolls daily 42d `C_m` / 7d `A_m` EWMAs, Streak decay/reset, and `Layoff Re-Entry` (`>= 42d` idle), (c) executes **Weekly Close** (`WEEKLY_CLOSE` `Non-Zero All-Muscles Bonus` ledger entry) on each crossed Week-Start Day boundary, and (d) executes **Quarterly Rollover** (generates immutable Rewind snapshot, hard-resets Seasonal Levels to Lv. 1, sets `unviewed_rewind_season_id`) on each crossed quarter boundary.
* **Active Recovery Windows:** Active `Deload`, `Injury` (per muscle/exercise), `Vacation`, and derived `Layoff Re-Entry` (`idle_days >= 42`).
* **Connectivity & Sync Queue:** `is_online` (boolean), `gemini_auth_configured` (boolean), `gdrive_backup_status` (`IDLE | QUEUED | UPLOADING | CONFLICT_PAUSED | FAILED`), `last_backup_at_utc`.

---

## Group A: Today Hub & Session Launch

### View 1: Today Hub (Root Screen)
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 1, CUJ 2, CUJ 7, CUJ 8.
   * **Entry Points:** App cold launch (runs Lazy Catch-Up Pass on app open and drops straight here on First Launch with zero onboarding gate), return from any spoke, Pause from Active Workout, or dismissing **View 12 (Post-Workout Debrief)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Active Workout Draft summary: `draft_id`, `state` (`Idle | Draft | Active | Paused | Stale`), `template_name` (nullable), `origin_local_date`, `completed_set_rows_count`, `total_set_rows_count`, `elapsed_workout_ms`, `rest_remaining_ms`.
     * Pending Lootboxes: `pending_lootboxes[]` (`commit_id`, `segment_id`, `local_date`, `xp_delta_total` — all **finalized** segments with `finalization_status == FINALIZED && lootbox_opened == false`). *(Note: unfinalized `PENDING_DEBRIEF` segments do not count toward Today Hub totals, Levels, Streak, or Weekly Close until finalized by Debrief close or Lazy Catch-Up.)*
     * Active Branch & Open Cycle (nullable — having no active Branch is valid): `branch.id`, `branch.name`, `cycle.id`, `cycle.sequence_intact`, ordered list of `cycle_templates[]` (`template_id`, `name`, `status: pending|complete|skipped`), derived `next_expected_template`.
     * Active Recovery Windows: list of active `RecoveryWindow` (`type`, `start_local_date`, `end_local_date`, `target_muscle_ids[]`, `target_exercise_ids[]`), `pending_injury_checkin_ids[]` (from Lazy Catch-Up), + derived `layoff_reentry_active` boolean.
     * Character Summary: `athlete.seasonal_level`, `athlete.seasonal_xp`, `athlete.seasonal_xp_to_next`, `athlete.lifetime_level`, `athlete.effective_streak`, `athlete.free_rest_days_allowed` (`1–3`), `athlete.free_rest_days_remaining` (`0..free_rest_days_allowed`), 9-muscle summary (`muscle_id`, `capacity_42d`, `nonagon_normalized_score` [$N_m = \min((C_m / \sum C) / T_m, 2.0)$], `acute_7d`, `freshness`, `neglect_state`, `cold_start`), `cardio_weekly_stamina_ratio`, `user_preferences.stick_figure_mode`.
     * Bodyweight Summary: `bodyweight_eff` (7d MA if `>= 2` readings in trailing 7d, else last reading, else `null`), `latest_bodyweight_record` (`value`, `unit`, `local_date`), `today_checkin_logged` (boolean).
     * Pinned Custom Charts: ordered list of `CustomChartConfig` + computed time-series points.
     * Exercise Contribution Graph: daily aggregates over rolling window (`local_date`, `commit_count`, `daily_systemic_load`, `daily_xp_awarded`, `active_recovery_modes[]`), plus `has_archived_rewinds` boolean.
     * Quarterly Rollover Check (populated by Lazy Catch-Up): `unviewed_rewind_season_id` (nullable).
   * **Write:**
     * Runs deterministic **Lazy Catch-Up Pass** on mount/foreground when `current_local_date > last_catchup_local_date`.
     * Direct inline mutations limited to dismissing the Quarterly Rollover banner (`mark_rewind_banner_seen`) or unpinning/reordering Pinned Charts (`CustomChartConfig.pinned`, `pin_order`). All workout/bodyweight mutations navigate to child modals/screens.
3. **Interactive Elements**
   * **Primary Workout Action Control:**
     * If `state == Idle` → opens **View 3 (Workout Template Picker)** (starting a new workout; finishing on the same `local_date` and timezone appends a new `CommitSegment` to today's Commit).
     * If `state in {Draft, Active, Paused}` → resumes **View 5 (Active Workout Canvas)** (transitioning `Paused → Active` if paused).
     * If `state == Stale` → opens **View 2 (Stale Draft Resolution Modal)**.
   * **`Pending Lootbox` Control *(visible when `pending_lootboxes.length > 0`)*:** Opens **View 12 (Post-Workout Debrief & Loot Chest)** in finalized reveal mode for the oldest/selected unviewed segment to play the Loot Chest reveal and mark `lootbox_opened = true` (recovering cleanly after an accidental crash during Debrief or early dismissal).
   * **Active Branch Summary Control:** Tap to navigate to **View 13 (Branches & Templates Hub)**; quick-launch tap on `next_expected_template` opens **View 3** pre-selected to that template.
   * **Active Recovery Banner / Injury 14d Check-In Prompt / Manage Recovery Control:** Opens **View 25 (Recovery Window Manager)**.
   * **Character / Body Map / Nonagon Summary Controls:**
     * Tap overall header → **View 26 (Character Sheet)**.
     * Tap a specific muscle region/skill badge → opens the **Canonical Sub-Region Overlay** (tracking `caller_view = TODAY_HUB` so closing returns directly to **View 1**, while also offering 1-tap `Open Muscle Deep-Dive` → **View 19**).
   * **1-Tap Bodyweight Control:** Opens **View 4 (Quick Bodyweight Entry Modal)**.
   * **Pinned Custom Chart Controls:** Tap chart → **View 20 (Custom Chart Builder)** (edit mode) or **View 18 (Data Lab Overview)**; overflow menu → `Unpin`, `Reorder`.
   * **Exercise Contribution Graph Controls:** Tap any day cell (`local_date`) → opens **View 21 (Workout History)** filtered to that `local_date` (or directly **View 22 (Commit Detail)** if exactly 1 commit exists on that date); tap `Past Quarterly Rewinds` link → **View 27 (Quarterly Rewind View)** / archive list.
   * **Quarterly Rollover Banner (conditional):** Tap → **View 27 (Quarterly Rewind View)** for the just-closed Season.
   * **Spoke Navigation Controls:** Navigate to Data Lab & History (**View 18 / 21**), Character Sheet (**View 26**), Branches & Templates (**View 13**), Exercise Library (**View 28**), Settings (**View 30**).
4. **UI States**
   * **Loading:** Skeleton/placeholder slots for derived analytics (Nonagon, Body Map, Pinned Charts, Contribution Graph) while Lazy Catch-Up and local DB/cache hydrate; Primary Workout Action and Navigation remain interactive immediately once Draft state is read.
   * **Empty (First Launch / Zero Commits):** Displays `Idle` workout trigger, zero Pending Lootboxes, "No active Branch" state with link to create/browse Templates or start Blank Slate, Athlete Lv. 1 / `0 XP`, Cold-Start baseline indicators on all 9 muscles, "No bodyweight logged" prompt, empty Contribution Graph, and zero Pinned Charts (with prompt to create/pin in Data Lab).
   * **Error:** If derived analytics cache computation fails, surface inline retry notice per module without blocking Start Workout or Navigation. If local DB read fails critically, show recovery prompt linking to Settings Restore (**View 30**).
   * **Success:** All summary modules populated with localized units (`lb`/`kg`, `mi`/`km`), Pending Lootbox trigger if any unopened chest exists, and live Draft timer status if a session is active/paused.
5. **Sync / Latency Behavior**
   * **Lazy Catch-Up Pass:** Executes deterministically on app open/foreground before hydrating derived modules.
   * **Draft & Timer Status:** Live subscription to local Foreground Timer Service (1s tick while `Active` or while `Paused` with active Rest Timer).
   * **Summary Metrics & Charts:** Fetch once on view focus/mount from local materialized cache; re-fetch reactively on return from Commit, Debrief/Lootbox open, Amend, Delete, Bodyweight Entry, Recovery Window edit, Import, or Unit Toggle. Zero network dependency.

---

### View 2: Stale Draft Resolution Modal
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 1, Section 5.4 (Stale Draft Rule: inactivity `> 18 hours`).
   * **Entry Points:** Automatic modal trigger on Today Hub mount or when user taps Resume on a Draft whose `now - last_activity_at_utc > 18h` (halting any running Elapsed Timer at `last_activity_at_utc`).
2. **Data Requirements (Read/Write)**
   * **Read:** `draft.id`, `draft.origin_local_date` (formatted e.g. `"Draft from Nov 24"`), `draft.template_name` (nullable), `logged_sets_count` (completed sets), `unlogged_sets_count` (remaining uncompleted sets), `first_set_timestamp_utc` (determines Season attribution per Edge Case 7).
   * **Write:**
     * Option 1 *(Commit Logged & Copy Remaining)*: Immediately persists completed sets as a raw `Commit` / `CommitSegment` using `origin_local_date` (`finalization_status = PENDING_DEBRIEF`, `lootbox_opened = false`; XP/engine outputs finalize once when Debrief closes), AND creates a fresh standalone `Draft` dated today (`workout_template_id = null`, storing `copied_from_template_name` for display only) containing the unlogged sets.
     * Option 2 *(Commit Logged Only)*: Immediately persists completed sets using `origin_local_date` (`finalization_status = PENDING_DEBRIEF`, `lootbox_opened = false`) and clears `Draft`.
     * Option 3 *(Carry Forward Plan)*: Updates `Draft` timestamps/date to today (`Stale → Draft`) preserving planned sets (when `logged_sets_count == 0`).
     * Option 4 *(Discard)*: Transitions `Draft → Discarded` and deletes uncommitted draft records.
3. **Interactive Elements**
   * **Commit Logged Sets & Copy Remaining Plan to Today** *(visible ONLY when `logged_sets_count > 0 && unlogged_sets_count > 0`)* → persists past raw sets as `PENDING_DEBRIEF`, stages the fresh standalone Draft for today, and opens **View 12 (Post-Workout Debrief)** for the past commit (closing Debrief finalizes XP/engines once, presents Loot Chest, and returns to Today Hub with the new Draft ready to resume).
   * **Commit Logged Sets Only** *(visible when `logged_sets_count > 0`)* → persists past raw sets as `PENDING_DEBRIEF` and opens **View 12 (Post-Workout Debrief)** bound to `origin_local_date`.
   * **Carry Forward Plan to Today** *(visible when `logged_sets_count == 0`)* → transitions to **View 5 (Active Workout Canvas)** with refreshed targets for today.
   * **Discard Stale Draft** *(always visible)* → secondary confirmation → transitions to `Idle` on **View 1**.
4. **UI States**
   * **Loading:** Processing indicator during atomic commit/copy transaction.
   * **Empty:** N/A (modal only renders when a Stale Draft exists).
   * **Error:** Inline error if commit transaction fails; preserves Stale Draft intact for retry.
   * **Success:** Displays exact draft date, logged/unlogged counts, and only the valid resolution actions for that count combination.
5. **Sync / Latency Behavior**
   * Evaluated locally on mount; mutations execute atomically against local DB before dismissing modal.

---

### View 3: Workout Template Picker (Session Launch Screen / Modal)
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 1, CUJ 2, CUJ 3.
   * **Entry Points:** Primary Start Workout trigger on **View 1 (Today Hub)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Active Branch (nullable) & Open Cycle `next_expected_template` (first `pending` template in list order).
     * `best_fit_template`: highest-scoring available Workout Template ranked by current Muscle Freshness (`C_m - A_m`) and Neglect priority (`A_m / C_m`), respecting active Injury exclusions.
     * All `WorkoutTemplate` records (grouped by Active Branch vs. Standalone / Other Branches): `id`, `name`, `targeted_muscle_ids[]`, `exercise_count`, `has_muscle_slots`, `estimated_duration_min`, `cycle_status` (`pending|complete|skipped|null`).
     * Active `Deload` / `Injury` flags (to display target adjustment indicators).
     * User's `effort_slider` initial value (default `5`, integer `0–10`).
   * **Write:**
     * **Pre-Start Guard:** If any prior `CommitSegment` is still `finalization_status == PENDING_DEBRIEF` (e.g., same-day append after a crash), atomically **finalizes** that pending segment first (setting `finalization_status = FINALIZED`, leaving `lootbox_opened = false` if unviewed) before instantiating the new Draft.
     * On Template or Blank Slate launch: creates a new `Draft` (`state = Draft`), stores `effort_slider` (`0–10`), resolves any **Muscle Slots** via neglect-aware auto-fill, runs **Prediction Engine (Tiers 0–2)** to populate initial planned sets (applying Deload `-40%` sets / `-10%` Anchor scaling if Deload is active).
3. **Interactive Elements**
   * **`0–10` Effort Slider:** Integer slider (`0` = `0%` overload / `3.0 RIR` to `10` = `+4.0%` / `0.0 RIR`); updates displayed target intensity description and persists to the created Draft.
   * **`Next Expected Template` Action** *(hidden if no active Branch)*: Instantiates Draft from that Template → navigates to **View 5 (Active Workout Canvas)**.
   * **`Best Fit Template` Action** *(hidden if zero Templates exist)*: Instantiates Draft from recommended Template → **View 5**.
   * **Template List Items:** Tap any Branch or Standalone Template → instantiates Draft → **View 5**.
   * **`Plan with AI / Local` Button:** Navigates to **View 16 (Competing Single-Workout Planner)** passing current `effort_slider`.
   * **`Copy Commit` Button:** Opens commit selector (filtered **View 21** picker mode) → selecting a Commit clones its exercises/sets into a standalone Draft (`workout_template_id = null`) → **View 5**.
   * **`Blank Slate` Button:** Creates empty standalone Draft (`workout_template_id = null`, `effort_slider`) → **View 5**.
   * **Close / Back:** Returns to **View 1 (Today Hub)** without creating a Draft.
4. **UI States**
   * **Loading:** Brief computation state while ranking `Best Fit Template` and hydrating template list; also brief progress state when instantiating a Template Draft (auto-filling Muscle Slots + running Tier 0–2 predictions).
   * **Empty (No Templates / No Active Branch):** Hides `Next Expected` and `Best Fit` cards; prominently exposes `Blank Slate`, `Plan with AI / Local`, `Copy Commit` (if `>= 1` commit exists), and a link to **View 14 (Manual Template Builder)**.
   * **Error:** If auto-fill or prediction fails for a specific slot/exercise, falls back gracefully to Tier 0 (`"No baseline yet — log Set 1 to calibrate"`) rather than blocking launch.
   * **Success:** Displays `Next Expected` (when active Branch exists), `Best Fit`, `0–10` Effort Slider, quick launch paths, and browsable templates.
5. **Sync / Latency Behavior**
   * Fetched once on open from local DB; Draft instantiation runs locally in `< 100ms` (or async worker with loading indicator for large templates). Fully offline.

---

### View 4: Quick Bodyweight Entry Modal
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 7, Edge Case 1 (Bodyweight missing prompt).
   * **Entry Points:** 1-tap Bodyweight control on **View 1 (Today Hub)**, **View 26 (Character Sheet)**, or prompted inline when adding/logging a Bodyweight-relative exercise with zero Bodyweight history.
2. **Data Requirements (Read/Write)**
   * **Read:** `user_preferences.unit_system` (`lb` | `kg`), latest `BodyweightRecord` (`raw_value`, `unit`, `local_date`), current computed `Bodyweight_eff` (7d MA vs last single reading + reading count in trailing 7d), `today_checkin_xp_available` (boolean: `true` if no Bodyweight Check-In Ledger Entry exists for selected `local_date == today`).
   * **Write:**
     * Creates (or updates if editing an existing entry from Character Sheet) a `BodyweightRecord`: `id`, `raw_value`, `unit`, `timestamp_utc`, `utc_offset_minutes`, `local_date`.
     * If `local_date == today` and first check-in today: appends `+20 XP` **Bodyweight Check-In** `LedgerEntry` to Lifetime & Seasonal Athlete XP immediately (outside any Commit).
     * Recomputes derived `Bodyweight_eff` for charts and active Draft bodyweight-relative exercises (does NOT rewrite frozen past Commit XP per Edge Case 1).
3. **Interactive Elements**
   * **Weight Numeric Input:** Decimal input pre-filled with last recorded weight (or blank if none); unit toggle reflects/defaults to global unit preference.
   * **Date Selector:** Defaults to current `local_date`; allows selecting past `local_date` for backfill.
   * **Save Button:** Persists record, emits non-blocking `+20 XP` check-in toast (if earned), closes modal, and updates caller view.
   * **Cancel / Dismiss:** Closes modal without saving (if triggered from missing-BW prompt on an exercise, falls back to relative-only load display).
4. **UI States**
   * **Loading:** Instantaneous local write; disables Save button while persisting.
   * **Empty (No Prior Bodyweight):** Input blank; displays informational note that `Bodyweight_eff` will initialize from this reading.
   * **Error:** Inline validation error for non-positive or empty values (`value <= 0`) or future `local_date`.
   * **Success:** Shows current `Bodyweight_eff` calculation context (e.g., `"7-day avg (3 readings)"` vs `"Last reading"`) and confirmation toast upon save.
5. **Sync / Latency Behavior**
   * Local atomic write; optimistic immediate dismissal with toast notification; notifies active subscribers (`Today Hub`, `Character Sheet`, `Active Workout Canvas`, `Data Lab`).

---

## Group B: Active Workout Spoke

### View 5: Active Workout Canvas (Headerless Focus Screen)
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 1, CUJ 2, CUJ 4.
   * **Entry Points:** Launching a Draft from **View 3 (Template Picker)**, **View 16 (Planner)**, **View 22 (Copy Commit)**, or resuming from **View 1 (Today Hub)** / **View 2 (Stale Draft)**.
   * **Structural Chrome Rule:** Zero top navigation bar. System back navigation is intercepted to display **View 6 (Back-Navigation Pause Dialog)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Active `Draft`: `id`, `state` (`Draft | Active`), `origin_type` (`TEMPLATE | BLANK | AI | COPY`), `origin_local_date`, `workout_template_id` (nullable), `branch_id` (nullable), `effort_slider` (`0–10`), `elapsed_workout_ms`, `rest_remaining_ms`, `stopwatch_ms`, `completed_set_rows_count`, `total_set_rows_count` *(all rows in Draft: completed + remaining uncompleted)*, `total_completed_exercises`, `total_completed_reps`.
     * Ordered `DraftSections[]` (each standalone Exercise Section OR Merged Superset Group containing 2+ pinned exercises):
       * `section_id`, `is_superset_group`, `exercises[]` (`exercise_id`, `exercise_version_id`, `canonical_name`, `custom_section_title`, `setup_notes`, `rest_seconds_override`, `station_preset_snapshot`, `measurement_profile`, `is_cut_short`, `rir_feedback: null|EASY|MODERATE|HARD`, `auto_filled_from_muscle_slot_id`, `active_injury_flag`).
     * Ordered `DraftSets[]` per section (partitioned into **Completed Block** locked above, and **Remaining Planned Block** below):
       * `set_id`, `exercise_id`, `exercise_version_id`, `sequence_index`, `is_completed`, `completed_at_utc`, `planned_anchor`, `planned_reactive`, `actual_anchor`, `actual_reactive`, `is_unilateral_split`, `actual_reactive_left`, `actual_reactive_right`, `pinned_values_map`, `station_snapshot`, `effective_load_preview`, `attributes` (`warmup`, `drop_set`, `failure`, `finisher`, `rest_pause`), `auto_failure_triggered` (boolean, default `false`), `note` (nullable), `is_pr_flagged`, `prediction_tier` (`0|1|2`), `live_adjustment_chip` (nullable: `suggested_anchor`, `suggested_reactive`, `reason`).
     * Session-level Synergist Pre-Fatigue warning flags (from Freshness `C_m - A_m` and intra-session `F(m)`).
   * **Write:**
     * Complete Set (As-Planned or Custom Actual): Sets `is_completed = true`, writes `actual_*`, `completed_at_utc`, evaluates PR rule (canonical SI + epsilon). For automatic failure inference: ONLY if `auto_failure_triggered == false`, the set is NOT excluded by the Set Tag Matrix (`warmup`, `drop_set`, `rest_pause`, `finisher` are excluded), and parent exercise `is_cut_short == false`, then on shortfall (`actual_reactive < planned_reactive`) or `actual_reactive == 0` sets `attributes.failure = true` and `auto_failure_triggered = true` (at most once per set; if the user clears `[F]`, later edits never re-set it; the user can ALWAYS toggle `[F]` manually). Appends **Prediction Telemetry** row, transitions `Draft → Active` on Set 1 (starting Elapsed Timer), resequences out-of-order completed set to bottom of completed block, starts exercise's **Rest Timer** on every completed **working** set (including Drop Sets, Rest-Pause, Finishers, and every member of a Merged Superset Group; intentionally **does NOT fire** after `[W]` Warmup sets), and invokes **Prediction Engine Live Adjustment Layer** on remaining planned sets of that exercise (surfacing 1-tap suggestion chips bounded to `R ∈ [1, 30]` when divergence `>= 2` reactive units; never silently overwriting).
     * Un-Complete Set: Reverts `is_completed = false`, unlocks row, reverses `DONE!` footer state if active (no undo snackbar).
     * Inline Edit Metric / Toggle Attributes / Split or Unsplit `L/R` / Update Note: Updates `DraftSet` in place (manual entry accepts any non-negative integer reps, including `0` and `> 30`; user can always toggle `[F]`, and clearing `[F]` never re-triggers auto-failure on subsequent edits); recalculates `effective_load_preview` and Live Adjustment suggestions.
     * Delete Set: Removes `DraftSet` with 5-second Undo buffer (re-inserts on Undo).
     * Reorder Sections / Reorder Rows / Drag-to-Merge Superset Group (riffle-inserting `A1, B1, A2, B2...` with trailing uneven tail) / Extract Exercise from Superset Group: Updates `DraftSection` & `DraftSet` ordering/grouping.
     * Set Per-Exercise RIR Feedback (`Easy 4+` / `Mod ~2` / `Hard 0–1`) or `Cut Short` override: Persists on `DraftExercise` (RIR feedback feeds calibration/stimulus only and MUST NOT silently toggle or mutate any set's `[F]` flag).
     * Apply Live Adjustment Chip: Overwrites that planned row's `planned_anchor` / `planned_reactive` with the chip's suggestion and dismisses chip.
     * Finish Workout (`DONE!` or `Finish Workout`): Immediately persists the raw workout into a `Commit` / Same-Day-Same-Timezone `CommitSegment` (defined in **View 12**), sets `segment.finalization_status = PENDING_DEBRIEF` and `segment.lootbox_opened = false` (**no XP ledger entries written yet**), transitions `Active → Committed`, stops Foreground Timer Service, clears `Draft`, and opens **View 12 (Post-Workout Debrief)**.
3. **Interactive Elements**
   * **Exercise Header Text:** Tap → opens **View 8 (Unified Exercise Bottom Scrim)** focused on that exercise (temporarily isolating single exercise if inside a Merged Superset Group).
   * **Section Grab Handle (`≡`) / Header Drag:** Reorders sections (collapsing rows while dragging); dragging one section onto another merges into a Superset Group; dragging a pinned title out extracts it.
   * **Set Row — Right-Edge Achieved-Value Completion Target (`[6]` box ONLY — distinct from row drag handle and reactive metric cell):**
     * Press-and-Hold (`~150–200ms`) on the achieved-value completion box of an uncompleted row → Complete Set As-Planned.
     * Short Tap on the achieved-value completion box of an uncompleted row → opens **View 7 (Custom Achieved Entry)**.
     * Press-and-Hold (`~150–200ms`) on the achieved-value completion box of a completed row → Un-Complete (Undo) Set.
   * **Set Row — Metric Values:** Tap → opens **View 7 (Inline Metric Editor)**.
   * **Set Row — Attribute Tags (`[W][D][F]` / `Finisher` / `RP`):** Tap → opens **View 7 (Set Attributes Popover)**.
   * **Set Row — Reactive Metric Cell Hold + Slide (`~200ms`):** Toggles Unilateral `L/R` split/unsplit (bound exclusively to the reactive metric cell, not the right-edge completion box).
   * **Set Row — Swipe Left → Confirm Delete:** Deletes set + triggers 5s Undo snackbar.
   * **Set Row — Swipe Right → Confirm Swap:** Opens **View 11 (Smart Swap Flow)**.
   * **Set Row — Grab Handle (`≡`):** Vertical drag reorders row within its section or merged superset group (cannot drag row out of standalone section).
   * **Set Row — Overflow Menu (`⋮`) *(Mandatory Accessibility Fallback)*:** Exposes `Complete / Un-Complete`, `Edit Metrics`, `Attributes`, `Add/Edit Note`, `Split / Unsplit L/R`, `Swap`, `Delete`.
   * **Live Adjustment Suggestion Chip (on planned row):** 1-tap applies suggested target to that row; dismiss control ignores it.
   * **Per-Exercise Quick RIR Selector (shown when exercise's planned sets finish or via header menu):** Sets `Easy 4+` / `Mod ~2` / `Hard 0–1` (does NOT alter `[F]` flags).
   * **`+ Add Exercise` Bottom Action:** Opens **View 10 (Exercise Selector Sheet)** → upon selection, adds section and opens **View 8 (Exercise Bottom Scrim)**.
   * **Bottom Scroll Escape Links:** `Pause and go back` (triggers rest-timer-aware Pause → **View 1**) and `Finish Workout` (immediately commits & opens **View 12 Debrief** when `completed_set_rows_count >= 1`).
   * **`Jump to current set` Floating Trigger:** Appears only when the next uncompleted set scrolls outside viewport; tap scrolls to active set row.
   * **Pinned Floating Footer:** Tap body → opens **View 6 (Active Session Footer Drawer)**. Exposes reversible **`DONE!`** primary button **only** when **all** planned sets are completed (`total_set_rows_count >= 1 && completed_set_rows_count == total_set_rows_count`) → immediately commits & opens **View 12 (Post-Workout Debrief)**.
4. **UI States**
   * **Loading:** Brief hydration state when restoring a Draft from local DB; brief commit indicator during immediate commit on `DONE!` / `Finish Workout`.
   * **Empty (Blank Slate Draft):** Zero exercise sections (`total_set_rows_count == 0`); displays `+ Add Exercise` action, `Pause and go back`, and disabled/hidden `Finish Workout` & `DONE!` until `completed_set_rows_count >= 1`.
   * **Error:**
     * Missing Bodyweight on a Bodyweight-relative exercise → inline 1-tap prompt opening **View 4 (Quick Bodyweight Entry)** while displaying relative-only load.
     * Excess assistance (`raw_input` negative exceeding `Bodyweight_eff`) → clamps `effective_load_preview` to `0` without erroring.
     * Tier 0 Cold Start exercise → displays `"No baseline yet — log Set 1 to calibrate"` on planned rows.
     * Predicted suggestion exceeding `30` reps → displays `∞` indicator per Edge Case 11 (manual entry still accepts any non-negative integer reps, e.g., `100+`).
   * **Success:** Active set list with clearly separated locked completed sets, remaining planned sets, live timers in footer, and immediate state feedback.
5. **Sync / Latency Behavior**
   * **Optimistic & Immediate Local Persistence:** Every set completion, edit, reorder, and attribute toggle updates UI state immediately and writes synchronously/rapidly to local DB so process death never loses a logged set.
   * **Live Timer Subscription:** Footer receives 1s monotonic clock updates from the Android Foreground Service.
   * **Prediction Engine Live Adjustment:** Triggered asynchronously on working set completion or inline metric commit (`< 50ms` local compute); surfaces chips non-destructively without moving cursor focus.
   * **Backgrounding Rule:** Backgrounding the app NEVER pauses the workout or timers.

---

### View 6: Active Session Footer Drawer & Back-Navigation Pause Dialog
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 1, CUJ 2.
   * **Entry Points:** Tap Pinned Floating Footer on **View 5** (Drawer); system Back gesture on **View 5** (Pause Confirmation Dialog).
2. **Data Requirements (Read/Write)**
   * **Read:** `draft.effort_slider` (`0–10`), `timer_mode` (`REST_COUNTDOWN | STOPWATCH`), `rest_remaining_ms`, `rest_duration_ms`, `stopwatch_ms`, `stopwatch_running`, `elapsed_workout_ms`, `completed_set_rows_count`, `total_set_rows_count`.
   * **Write:**
     * Update `draft.effort_slider`: Persists new value and recalculates predictions for **future uncompleted planned rows only** (completed sets untouched).
     * Timer controls: Adjusts active Rest Timer (`-30s` clamped to `>= 0`, `+30s`, `Skip` sets remaining to `0`) or controls Stopwatch (`Start`, `Pause`, `Reset`).
     * Pause Workout: Sets `Draft.state = Paused`; if Rest Timer is running, sets `pending_pause_on_rest_zero = true` (Elapsed Timer continues until Rest hits `0:00`, then automatically pauses Elapsed Timer); if no Rest Timer is active, pauses Elapsed Timer immediately.
     * Finish Workout Early: Immediately persists the raw workout (`Active → Committed`, `finalization_status = PENDING_DEBRIEF`, zero XP written yet) and opens **View 12 (Post-Workout Debrief)**.
     * Discard Workout: Transitions `Draft → Discarded`, stops Foreground Timer Service, deletes uncommitted Draft.
3. **Interactive Elements**
   * **`0–10` Effort Slider (Drawer):** Live drag adjusts target intensity; on release recalculates uncompleted rows.
   * **Timer Mode Toggle (`Rest Timer` / `Stopwatch`):** Switches active secondary timer display/controls.
   * **Rest Timer Controls (`-30s`, `+30s`, `Skip`):** Mutates Foreground Service monotonic deadline.
   * **Stopwatch Controls (`Start/Pause`, `Reset`):** Mutates Foreground Service stopwatch.
   * **`Pause & Return to Hub` (Drawer & Back Dialog):** Executes rest-timer-aware Pause → navigates to **View 1 (Today Hub)**.
   * **`Finish Workout Early` (Drawer):** Enabled when `completed_set_rows_count >= 1` → immediately commits & opens **View 12 (Post-Workout Debrief)**.
   * **`Discard Workout` (Drawer):** Opens destructive confirmation dialog → on confirm, discards Draft and returns to **View 1**.
   * **`Cancel` (Back Dialog / Drawer Dismiss):** Closes overlay and stays on **View 5**.
4. **UI States**
   * **Loading:** None (except brief processing during `Finish Workout Early` atomic commit).
   * **Empty:** If no Rest Timer is actively counting down, Rest controls show idle state (`0:00`) with option to start manual rest or switch to Stopwatch.
   * **Error:** `Finish Workout Early` disabled with tooltip/hint if `completed_set_rows_count == 0` (prompts Discard or Pause instead).
   * **Success:** Live countdown/stopwatch readouts synchronized with Foreground Service notification.
5. **Sync / Latency Behavior**
   * Live 1s subscription to Foreground Timer Service; timer mutations dispatch immediately to Foreground Service; Effort Slider recalculates planned rows asynchronously on release.

---

### View 7: Set Inline Entry, Attributes Popover & Per-Set Note Modal
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 1, CUJ 2, Section 2.3 (Set Tag & Attribute Matrix, Per-Set Notes).
   * **Entry Points:** Short tap achieved-value box (`Custom Achieved Entry`), tap metric value (`Inline Metric Editor`), tap attribute tag (`Attributes Popover`), or `⋮` menu (`Edit Metrics`, `Attributes`, `Add/Edit Note`) on **View 5** or **View 8**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Target `DraftSet`: `measurement_profile` (Anchor dimension + unit, Reactive dimension + unit, Pinned dimensions + values), `station_snapshot.increment_step`, `planned_*`, `actual_*`, `is_unilateral_split`, `actual_reactive_left`, `actual_reactive_right`, `attributes` (`warmup`, `drop_set`, `failure`, `finisher`, `rest_pause`), `auto_failure_triggered` (boolean), `note`.
     * Parent `DraftExercise`: `is_cut_short`.
   * **Write:**
     * Metric Editor: Updates Anchor, Reactive (`L/R` if split — accepts **any non-negative integer reps**, including `0` and `> 30` such as `100+`), and/or Pinned values on `DraftSet`. If opened via Short Tap on achieved-value box, marks `is_completed = true`, evaluates automatic `[F]` inference **at most once per set** (`auto_failure_triggered == false`, respecting matrix exclusions `[W]`/`[D]`/`RP`/`Finisher`/`Cut Short`), triggers PR check, fires **Rest Timer on working sets only** (never on `[W]` Warmup sets), and runs Live Adjustment Layer.
     * Attributes Popover: Updates boolean flags on `DraftSet` (`warmup`, `drop_set`, `failure`, `finisher`, `rest_pause`) and/or `DraftExercise.is_cut_short`. User can **always** manually set or clear `failure` (`[F]`); clearing `failure` keeps `auto_failure_triggered = true` so later edits never re-set `[F]` automatically. Changing `warmup` updates whether the set produces Stimulus/XP and whether completing it fires the Rest Timer.
     * Note Modal: Updates `DraftSet.note` (freeform string).
3. **Interactive Elements**
   * **Custom Numeric Keypad & `±` Equipment-Increment Steppers:** Increments/decrements Anchor by `station_snapshot.increment_step` and Reactive by `1` (or profile step); allows arbitrary non-negative integer reps (`0`, `31`, `100+`).
   * **Unilateral `L` / `R` Paired Inputs (when split):** Independent Left and Right reactive fields (mean used for Stimulus; `min(L, R)` for PR/Calibration/Failure).
   * **Save / Tap-Outside-to-Save:** Commits edited values and dismisses overlay.
   * **Attribute Multi-Select Toggles:** Toggle `Warmup [W]`, `Drop Set [D]`, `Failure [F]` (always user-overridable), `Finisher`, `Rest-Pause [RP]` (each displaying full canonical name and brief effect summary, e.g., `"0 Stimulus / 0 XP / No Rest Timer"`, `"Excluded from top-set A1"`).
   * **Freeform Note Text Input + Clear/Save:** Edits per-set note.
4. **UI States**
   * **Loading:** None.
   * **Empty:** Empty note field shows placeholder; `0` reactive entry explicitly allowed (triggers `0`-rep failed attempt rules).
   * **Error:** Rejects negative values for non-relative dimensions; permits negative `raw_input` ONLY for `Bodyweight ± Relative Load` profiles (assisted exercises). Never rejects large positive integer reps (`> 30`).
   * **Success:** Displays exact active measurement dimensions and commits cleanly on confirm/dismiss.
5. **Sync / Latency Behavior**
   * Immediate optimistic local state update; persists to local DB on save/dismiss; triggers local Live Adjustment recalculation on metric commit.

---

### View 8: Unified Exercise Bottom Scrim (Setup, Set Builder & Context Sheet)
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 1, CUJ 2, Section 2.3, Section 2.4.
   * **Entry Points:** Tap any Exercise Header Text on **View 5 (Active Workout Canvas)**, or automatically presented after selecting an exercise from **View 10 (Exercise Selector Sheet)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Exercise & Active Version: `exercise.id`, `exercise.canonical_name`, `custom_section_title`, `exercise.setup_notes`, `draft_exercise.rest_seconds_override` (falling back to template/exercise/global default), `active_version` (`version_number`, `major_subregion_ratios`, `measurement_profile`, `family_id`, `systemic_cost_factor`), `station_preset_snapshot`.
     * Today's Draft Sets for this exercise (completed + remaining planned).
     * Prediction Engine outputs: Quick-Add Pill targets (recommended strictly within `R ∈ [1, 30]`: `Warmup (1 set)`, `Warmup Ramp (×2–3)` eligible flag when 1st exercise of a fresh major muscle, `Strength`, `Endurance`, `Last Set`), live ghost Anchor/Reactive suggestion for next manual set, fatigue-adjusted `% Overload` delta (or `∞` when suggested `R > 30`), current intra-session fatigue `F(m)`.
     * History & Analytics (scoped to `(Exercise lineage, active Pinned Tuple)` with option to view all tuples):
       * Same-muscle Anchor × Reactive Projection Graph curve ($A(R) = A_{1,e} \cdot R^{-k_e}$, strictly bounded to **`R ∈ [1, 30]`**) + today's plotted points.
       * Multi-Day History list (prior commits containing this exercise: `local_date`, sets, attributes, notes, station snapshot).
       * Rep-Max PR Table (`1RM–15RM` or integer Reactive best Anchors per Pinned Tuple, including exact-rep PRs for `R > 30` if logged).
       * Est. 1RM ($A_{1,e}$) & Volume trend series.
       * Calibration Card (`s_{e,m}`, `k_e`, `MSI_m`, prediction tier `0/1/2`, session count, clamp band `±15%` vs `±5%`).
       * Version History list (`v1`, `v2`, … metadata & timestamps).
   * **Write:**
     * Edit `rest_seconds_override`: Persists **ONLY to the active Draft** (`DraftExercise.rest_seconds_override`). Does NOT mutate the canonical `Exercise` or `WorkoutTemplate` directly; writes back to `WorkoutTemplate` **only** if `"Update Workout Template"` is checked on **View 12 (Debrief)**.
     * Edit `setup_notes` (mutates Exercise directly; **non-version-triggering**).
     * Quick-Add Pill tap or Manual `+ Add Set`: Appends `1` (or `2–3` for Warmup Ramp) planned `DraftSet` rows to today's Draft using active `exercise_version_id` and `station_preset_snapshot` (manual entry accepts any non-negative integer reps).
     * Tap-to-Copy Multi-Day History item: Copies historical set(s) into today's planned Draft rows (adapting station/unit if needed).
     * Edit/Complete/Delete today's rows inline (same mutations as View 5).
     * Toggle `Cut Short` on exercise.
3. **Interactive Elements**
   * **Rest Timer Override Control (`⏱ Ns`):** Opens duration picker to override rest duration for this exercise in **today's Draft only**.
   * **Station Badge Control:** Opens **View 9 (Station Preset, Load Mode & Plate Calculator Sheet)**.
   * **Setup Notes Field:** Inline editable text field (auto-saves on blur).
   * **Edit Exercise / Manage Versions Control:** Opens **View 29 (Exercise Editor)** (structural edits mid-workout create new `Exercise Version` for **future/unlogged sets only**, never mutating already-logged sets).
   * **Quick-Add Pills:** `Warmup (1 set)`, `Warmup Ramp (×2–3)` *(conditional)*, `Strength`, `Endurance`, `Last Set` → each appends pre-populated planned row(s).
   * **Manual Set Input + `+ Add Set`:** Displays live ghost suggestions & `% Overload` as user edits values; tap `+ Add Set` appends row.
   * **Pinned Tuple Filter Selector** *(when exercise has `>= 1` Pinned Metric)*: Switches history/PRs/projection curve across distinct Pinned Tuples.
   * **Multi-Day History Rows:** Tap any historical set/day to copy into today's Draft.
   * **Version History Sidebar/Toggle:** Expands read-only list of prior `Exercise Version` snapshots.
   * **Dismiss Scrim:** Returns focus to **View 5 (Active Workout Canvas)** (restoring full Superset Group view if isolated).
4. **UI States**
   * **Loading:** Set Builder renders immediately from Draft; lower analytics (Projection Graph, Multi-Day History, PR Table, 1RM trend) load asynchronously with section placeholders.
   * **Empty (Tier 0 / Never Performed):** History, PR Table, and 1RM trend show empty state; Set Builder displays `"No baseline yet — log Set 1 to calibrate"` and hides `Last Set` quick-add pill.
   * **Error:** Missing bodyweight on bodyweight-relative exercise shows 1-tap trigger to **View 4**; invalid manual input disables `+ Add Set`.
   * **Success:** Full setup controls, live overload preview, and historical/calibration context accessible in one scrollable sheet.
5. **Sync / Latency Behavior**
   * Lower analytics fetched once per scrim open (re-queried if Pinned Tuple changes or a set is completed while open).
   * Ghost suggestions & `% Overload` recompute locally with a `250ms` debounce while typing manual values. Fully offline.

---

### View 9: Station Preset, Load Mode & Plate Calculator Sheet
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 1, CUJ 2, Section 2.3 (Station Preset & Canonical Effective Load).
   * **Entry Points:** Tap Station Badge inside **View 8 (Exercise Bottom Scrim)**, or from **View 28 / 29 (Exercise Library / Editor)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * List of saved `StationPreset` entities (`id`, `name`, `pulley_ratio`, `load_mode: TOTAL|PER_HAND|UNILATERAL`, `base_weight`, `increment_step`, `input_unit`).
     * Current exercise/draft `station_snapshot` & active `raw_input` (for live preview).
     * Current `Bodyweight_eff` (when exercise uses `Bodyweight ± Relative Load`).
     * Derived `effective_load` preview: $L_{\text{eff}} = \max(0, (\text{raw\_input} \times \text{pulley\_ratio} + \text{base\_weight}) \times M_{\text{mode}} + L_{\text{bw}})$.
     * Optional Plate Calculator inventory/barbell config (Could-Have stretch).
   * **Write:**
     * Apply selected or custom Station configuration to current exercise's upcoming/unlogged Draft sets (does NOT create a new `Exercise Version`; does NOT rewrite already-completed sets' frozen `station_snapshot`).
     * Create / Update / Delete reusable `StationPreset`.
3. **Interactive Elements**
   * **Saved Preset Selector:** 1-tap applies a saved `StationPreset`.
   * **Load Mode Selector (`Total` | `Per-Hand` | `Unilateral`):** Updates $M_{\text{mode}}$ (`1`, `2`, `1`) and live $L_{\text{eff}}$ preview.
   * **Pulley Ratio Input:** Numeric/fraction input (e.g., `1.0`, `0.5`, `0.25`).
   * **Base Weight & Increment Step Inputs:** Numeric inputs in active `input_unit`.
   * **Input Unit Selector:** Allows per-station override (e.g., `kg` cable stack in an `lb` gym, or `PSI` for Keiser).
   * **Save as Reusable Preset Control:** Prompts preset name and persists `StationPreset`.
   * **Plate Calculator Tab/Expander *(Could-Have)*:** Computes per-side plate breakdown for current `raw_input` minus `base_weight`.
   * **Apply / Done Button:** Persists snapshot to Draft/Exercise and closes sheet.
4. **UI States**
   * **Loading:** Instantaneous local read.
   * **Empty:** Zero custom presets shows default `"Standard (1:1, Total)"` option + form to configure/save new presets.
   * **Error:** Validation error if `pulley_ratio <= 0`, `increment_step <= 0`, or `base_weight < 0`. Displays clamp notice if assistance exceeds `Bodyweight_eff` (`L_eff clamped to 0`).
   * **Success:** Live computed $L_{\text{eff}}$ updates immediately on every parameter change.
5. **Sync / Latency Behavior**
   * Purely local synchronous state computation; persists to local DB on Apply/Save.

---

### View 10: Exercise Selector Sheet (Two-Path Discovery)
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 1, CUJ 3, Section 2.3 (Two-Path Discovery).
   * **Entry Points:** Tap `+ Add Exercise` on **View 5 (Active Workout Canvas)** or inside **View 14 (Manual Workout Template Builder)** / **View 23 (Retroactive Logger)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Local Exercise catalog (`~200–250` curated + user custom): `id`, `canonical_name`, `synonyms[]`, `family_id`, `primary_muscle_ids[]`, `sub_region_tags[]`, `movement_verb`, `equipment_type`, `is_hidden`, `last_performed_local_date`, `active_injury_flag`.
     * Filter state: `search_query`, `selected_muscle_id`, `selected_movement_verb` (`press|row|fly|curl|extension|raise|pulldown|compound`), `selected_equipment`, `show_hidden` (boolean, default `false`).
   * **Write:**
     * Toggle `exercise.is_hidden` (via row overflow `⋮ → Hide/Unhide` or long-press; **non-version-triggering**, removes from default Quick Search without affecting Templates or history).
     * Selection returns chosen `exercise_id` to caller (adding section to Draft or Template).
3. **Interactive Elements**
   * **Path 1 — Structured Filter Chips:** Major Muscle Group filter, Movement Verb filter (`press`, `row`, `fly`, `curl`, `extension`, `raise`, `pulldown`, `compound`), Equipment filter, `Clear Filters`.
   * **Path 2 — Name / Synonym Typeahead Input:** Instant local substring + synonym match search.
   * **`Show Hidden` 1-Tap Chip:** Toggles inclusion of hidden catalog exercises in results.
   * **Exercise Result Row:** Tap → selects exercise (if on Active Workout Canvas, appends section and opens **View 8 Scrim**; if on Template Builder, appends to Template). Row `⋮` menu → `Hide / Unhide`, `Edit Exercise` (**View 29**).
   * **`+ Add New Exercise` Action:** Opens **View 29 (Exercise Editor & Gemini AI Creator)** pre-seeded with current `search_query` and active filters.
   * **Add Muscle Slot Option *(visible ONLY when opened from View 14 Manual Template Builder)*:** Inserts an auto-filling Muscle Slot instead of a specific Exercise.
4. **UI States**
   * **Loading:** Instantaneous local indexed query.
   * **Empty (No Enabled Matches):** Displays count of matching hidden exercises (if any) with 1-tap `Show Hidden` action, plus prominent `+ Add New Exercise (with Gemini AI Assist)` button.
   * **Error:** N/A (local catalog query).
   * **Success:** Filtered list sorted by relevance / recent usage, indicating Injury flags if active.
5. **Sync / Latency Behavior**
   * Local indexed search updated synchronously (or `100ms` debounce) per keystroke. Fully offline.

---

### View 11: Smart Swap Flow (Candidate List & Swap Confirmation)
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 4.
   * **Entry Points:** Swipe-right → Swap or `⋮ → Swap` on a Set Row in **View 5**, or 1-tap swap on an auto-filled Muscle Slot in **View 5**.
2. **Data Requirements (Read/Write)**
   * **Read (Step 1 — Candidate List):**
     * Source `DraftExercise` & `DraftSet`: `exercise_id`, `family_id`, `primary_muscle_ids[]`, `sub_region_ratios`, `is_in_superset_group`, `remaining_uncompleted_sets_count`.
     * Candidate Exercises (excluding active Injury-flagged exercises unless explicitly shown): `exercise_id`, `canonical_name`, `overlap_score_pct` (computed from Primary Muscle & Sub-Region match), `same_family` boolean, `same_subregion` boolean, `equipment_type`, `is_hidden`, Tier 1/2 calibrated target prediction (`predicted_anchor`, `predicted_reactive`, `prediction_tier`), `active_injury_swap_recommended` boolean.
   * **Read (Step 2 — Confirmation):**
     * Selected replacement Exercise, calibrated predicted targets for affected set(s), `remaining_uncompleted_sets_count`, `inherits_superset_group` boolean.
   * **Write (on Confirm):**
     * If **`This Set Only`**: Replaces `exercise_id` / `exercise_version_id` / targets on the single targeted staged `DraftSet` (marking `was_swapped = true` for `Smart Improviser` XP tracking). Completed sets untouched.
     * If **`Remaining Sets (in this exercise)`**: Replaces `exercise_id` / `exercise_version_id` / targets across all uncompleted staged `DraftSet` rows of that exercise in today's Draft (inheriting Superset Group link if merged; preserving all already-completed sets untouched). Does NOT mutate the underlying `WorkoutTemplate` (permanent template update happens only if `"Update Workout Template"` is checked on **View 12 Debrief**).
3. **Interactive Elements**
   * **Filter Chips (Step 1):** `Same Family`, `Same Sub-Region`, Equipment filters, `Show Hidden`.
   * **Search Input (Step 1):** Narrow candidates by name/synonym.
   * **Candidate Row (Step 1):** Tap → advances to Step 2 (Swap Confirmation).
   * **Scope Selector (Step 2):** Mandatory radio/choice: **`This Set Only`** vs. **`Remaining Sets (in this exercise)`**.
   * **Confirm Swap Button (Step 2):** Mutates Draft and returns to **View 5 (Active Workout Canvas)**.
   * **Back / Cancel:** Returns to Step 1 or **View 5** with no changes.
4. **UI States**
   * **Loading:** Brief computation while ranking candidates by `% Overlap` and generating Tier 1/2 calibrated target previews.
   * **Empty:** If active filters match 0 candidates, prompts clearing filters or enabling `Show Hidden` (or launching **View 29** to create a new exercise).
   * **Error:** If replacement has incompatible Anchor unit class or no history, displays Tier 0 target (`"No baseline yet"`) on confirmation without blocking swap.
   * **Success:** Ranked list with `% Overlap` scores and calibrated target previews; clean scope confirmation screen.
5. **Sync / Latency Behavior**
   * Candidate scoring and Tier 1/2 previews computed locally on open (and on filter change); Draft swap commits atomically to local DB on confirm. Fully offline.

---

### View 12: Post-Workout Debrief & Loot Chest Screen (with Calibration Diff Drawer)
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 5 (Post-Commit Debrief Finalization & Loot Chest), CUJ 6 (`View Debrief / Replay Loot Chest` from Workout History), Pending Lootbox recovery from Today Hub.
   * **Entry Points:**
     * Automatically opened immediately **after** raw workout persistence (`finalization_status = PENDING_DEBRIEF`) when tapping `DONE!` or `Finish Workout` on **View 5 / 6** or Commit on **View 2 (Stale Draft)**.
     * **`Pending Lootbox`** entry point on **View 1 (Today Hub)** (for any finalized segment with `finalization_status == FINALIZED && lootbox_opened == false`).
     * **`View Debrief / Replay Loot Chest`** on **View 22 (Commit Detail)** (re-opens the full finalized Debrief & Loot Chest in read-only mode for XP, with an `Amend Commit` entry point).
   * **Lifecycle, Finalization & Crash Safety Rule:** Debrief is **NOT** a resumable workout state and has **no** `"Confirm Commit"` or `"Back / Add More Sets"` action. The raw workout is durably saved on finish (`PENDING_DEBRIEF`), each optional Debrief input persists immediately as entered, and **all derived engine outputs (Stimulus, Loads, Template Completion, Calibration, XP & Ledger, Levels, Update Template) compute and freeze ONCE atomically when Debrief closes**—whether **intentionally** (presenting the Loot Chest immediately) or **accidentally** (crash / process death, finalized on next app open by the Lazy Catch-Up Pass before any daily/weekly/quarterly rollovers, or before starting a new workout, leaving `lootbox_opened = false` so Today Hub surfaces `Pending Lootbox`). **`lootbox_opened` tracks ONLY whether the reveal animation was viewed—it never gates inputs or XP.** Continuing to train afterward requires tapping `"Start Workout"` as a new workout (which appends as a new `CommitSegment` to today's Commit if on the same `local_date` and timezone).
2. **Data Requirements (Read/Write)**
   * **Step A — Raw Commit / Append Persistence Executed Immediately Upon Finish (Prior to Opening View 12):**
     1. **Pre-Commit Guard:** If any earlier segment is still `PENDING_DEBRIEF`, finalize it first.
     2. **Same-Day Same-Timezone Append Check:** Look up whether a `Commit` already exists for `(target_local_date, current_timezone)` (`utc_offset_minutes` / IANA zone). If yes, **append** a new `CommitSegment` (`segment_index = N + 1`) to that `Commit`; if no (or if same `local_date` in a **different timezone**), create a new `Commit` with `segment_index = 1`.
     3. **Persist Raw Structural Hierarchy:** Durably store `CommitSegment` (`segment_id`, `origin_type: TEMPLATE|BLANK|AI|COPY|RETRO|IMPORT`, `workout_template_id`, `branch_id`, `cycle_id`, `effort_slider`, `overall_sentiment: null`, `update_template_requested: false`, `started_at_utc`, `finished_at_utc`, `elapsed_duration_ms`, `finalization_status = PENDING_DEBRIEF`, `lootbox_opened = false`), ordered `CommitSection[]` (`section_id`, `sort_order`, `is_superset_group`), ordered `CommitExercise[]` (`commit_exercise_id`, `section_id`, `exercise_id`, `exercise_version_id`, `canonical_name_snapshot`, `custom_section_title`, `sort_order`, `rest_seconds_used`, `rir_feedback`, `is_cut_short`, `was_swapped`), and ordered raw `CommitSet[]` (raw inputs, station snapshot, `exercise_version_id`, attributes, notes). **No XP ledger entries, Set Stimulus, Session Loads, Calibration updates, or Template Completion writes occur yet.**
     4. **Cleanup:** Stops Foreground Timer Service and deletes `Draft` (`Active → Committed`).
   * **Step B — Live Debrief Input Persistence (While `finalization_status == PENDING_DEBRIEF`):**
     * **Read:** Unanswered per-exercise RIR pills (`Easy 4+` / `Mod ~2` / `Hard 0–1`), `overall_sentiment` (5-tier enum), `commit.note`, `update_template_requested` boolean *(visible only when `segment.origin_type == TEMPLATE`)*, plus provisional raw workout summary.
     * **Write (Per-Answer Immediate Persistence):** Every RIR pill tap, sentiment pick, note edit, or `"Update Workout Template"` toggle **persists immediately to the segment in local DB as it is entered** so nothing is lost on crash. RIR feedback MUST NOT silently alter any set's `[F]` flag.
   * **Step C — Single Atomic Finalization Transaction (Executed Once on Intentional Debrief Close, OR by Lazy Catch-Up After Crash, OR Before Starting a New Workout):**
     1. **Apply Fallbacks for Unanswered Inputs:** Uses persisted RIR (or `2.0 RIR` fallback), persisted 5-tier sentiment (or `null`), persisted note, and persisted `update_template_requested`.
     2. **Capacity Engine & PRs:** Computes and freezes `set_stimulus` (`R_eff = min(R, 30)`), PR events, `session_muscle_loads`, `session_systemic_load`, `% of Expected`, `capacity_high_flags`, and updates 42d/7d EWMAs (`C_m`, `A_m`, Freshness, Neglect).
     3. **Template Completion & Branch Cycle Update (Evaluated Per Segment):** If `origin_type == TEMPLATE`:
        * **Tier 0 First-Run Auto-Complete:** If this is the Template's first-ever qualifying run (no prior `(Template, muscle)` baselines for its targeted muscles and NOT a sole `0`-rep working set), initializes `(Template, muscle)` baselines from this segment and marks the Template **`complete`**.
        * Otherwise marks **`complete`** if all non-injured targeted muscles reach `>= 80%` expected load (or `>= 50%` in Deload; sole `0`-rep working set fails completion).
        * **Cross-Branch Commit Rule:** If committed from a **different** Branch than the current active Branch, breaks the old active Branch's open Cycle `sequence_intact = false` and switches `user_preferences.active_branch_id` to the **committed Branch** (whose open Cycle becomes active). Off-branch Blank/AI/Copy/standalone-Template segments do NOT break `sequence_intact` or change the active Branch.
        * Updates `sequence_intact` and auto-closes the Cycle (opening a fresh Cycle) if all `2–7` Templates are now `complete|skipped`.
     4. **Calibration Engine:** Updates `s_{e,m}`, `k_e` (excluding working sets with `R > 30` from power-law curve fitting; `±15%` / `±5%` clamp), checks 13-week Reference Anchor re-anchor & continuity rescaling, freezes `calibration_diff_snapshot`.
     5. **XP & Ledger Engine (Per-Day Aggregation):** Aggregates the day's total Stimulus & Systemic Load across all finalized segments/commits sharing `local_date` (day's Systemic XP baseline = **sum** of each distinct Template's expected baseline finalized that day, or `max` if the exact same Template ran twice), computes **delta-XP** (`day_total_xp_after - day_total_xp_before`), appends `LedgerEntry` rows tied to this segment, and updates Seasonal & Lifetime Muscle & Athlete Levels.
     6. **Update Template Write-Back:** If `update_template_requested == true`, writes back layout, custom section titles, set counts, supersets, and rest overrides (never weights) to `WorkoutTemplate` (preserving retained `(Template, muscle)` baselines).
     7. **Freeze & Enqueue Backup:** Sets `segment.finalization_status = FINALIZED` and enqueues a **Google Drive Full-Snapshot Backup** job.
   * **Step D — Read (Finalized Commit Summary, Loot Chest Reveal & Calibration Diff Drawer — When `finalization_status == FINALIZED`):**
     * Frozen Commit & target `CommitSegment` summary: Workout Diff vs. recent baseline (per exercise & per muscle), Session Capacity `% of Expected` per targeted muscle, Systemic Capacity ratio `r`, Capacity High flags, Template Completion & Branch Cycle progress update, Sub-Region Balance shift (before vs. after), Same-Day Appended Segment badge (if `segment_index > 1`).
     * Itemized **XP Loot Chest** (for this segment's XP / delta-XP): Bucket A line items (Base Stimulus XP, Exercise Success/Failure bonuses, `M_cap` scaling, Well-Rounded & Overload Momentum multipliers, PR & Capacity High Crits), Bucket B line items, Same-Day Delta-XP note (if applicable), and Level-Up events (Seasonal & Lifetime Muscle + Athlete tracks).
     * **Calibration Diff Drawer Data:** Per-exercise `s_{e,m}` and `k_e` before/after values, clamp applied, and any Reference Exercise re-anchor events (`old_ref → new_ref`).
     * Queued Google Drive backup status indicator.
     * **Write (Loot Chest Reveal Viewed):** Completing/viewing the Loot Chest reveal sets `segment.lootbox_opened = true` (removing it from Today Hub's `Pending Lootbox` list). No XP or workout mutations happen here; post-finalization edits go strictly through `git commit --amend` (**View 22**).
3. **Interactive Elements**
   * **Debrief Input Phase Controls *(shown ONLY when `finalization_status == PENDING_DEBRIEF`)*:**
     * Per-Exercise Effort/RIR Pills (`Easy 4+` / `Mod ~2` / `Hard 0–1`) — auto-saved immediately on tap.
     * 5-Tier Overall Fatigue Sentiment Selector — auto-saved immediately on tap.
     * Optional Commit Note text input — auto-saved on edit/blur.
     * **"Update Workout Template"** single checkbox *(visible only when `segment.origin_type == TEMPLATE`)* — auto-saved immediately on toggle.
     * **`Close Debrief / Continue`** *(intentional Debrief close)* → executes **Step C (Single Atomic Finalization)** once, transitions to `FINALIZED`, and presents the **Loot Chest & Finalized Summary**.
   * **Finalized Summary & Loot Chest Phase Controls *(shown when `finalization_status == FINALIZED`, including Pending Lootbox and History Replay)*:**
     * **Loot Chest Reveal / Skip Control** *(when `lootbox_opened == false`)*: Marks `lootbox_opened = true`.
     * **`View Calibration Diff` Trigger:** Opens Calibration Diff Drawer.
     * **`Amend Commit` Entry Point *(when opened from Workout History)*:** Navigates to **View 22** in `git commit --amend` edit mode (since History Debrief is strictly read-only for XP).
     * **Segment Switcher *(when re-opened from History on a multi-segment Commit)*:** Inspects combined Commit or individual Segment debriefs/loot chests.
     * **Tap Muscle / Exercise Diff Row:** Optional jump to **View 19 (Muscle Deep-Dive)** after exit.
     * **`Done`:** Closes View 12 and navigates to **View 1 (Today Hub)** (or returns to **View 22** when opened from History).
4. **UI States**
   * **Loading:** Brief processing state while executing Step C atomic finalization on intentional Debrief close.
   * **Empty:** If user performed a sole `0`-rep working set (Edge Case 12), finalized summary displays valid Commit receipt with `0` Stimulus, `0 XP`, no Streak credit, and no Template completion.
   * **Error:** If queued Google Drive backup fails offline, displays non-blocking queued/offline status (Finalization succeeded 100% offline). If Step C finalization fails unexpectedly, `finalization_status` stays `PENDING_DEBRIEF` with all raw sets and entered Debrief inputs safely persisted for retry or Lazy Catch-Up recovery.
   * **Success:** Displays complete frozen Commit/Segment receipt, Loot Chest breakdown, and Calibration Diff drawer; remains permanently re-accessible read-only from Workout History (**View 22**).
5. **Sync / Latency Behavior**
   * Raw workout persistence completes atomically before View 12 mounts (crash-safe). Every optional Debrief answer persists immediately to local DB as entered. Finalization runs **once** atomically on intentional Debrief close (or via Lazy Catch-Up after crash), followed by async Google Drive backup.

---

## Group C: Branches, Templates & Planners Spoke

### View 13: Branches & Workout Templates Hub
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 1, CUJ 2, CUJ 3, Section 5.4 (Branch Cycle State Machine).
   * **Entry Points:** Spoke navigation from **View 1 (Today Hub)** or tapping the Active Branch summary card.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Active `Branch` (nullable) & Active Open `Cycle`: `branch.id`, `branch.name`, `cycle.id`, `cycle.started_at`, `cycle.sequence_intact`, ordered `cycle_templates[]` (`template_id`, `name`, `status: pending|complete|skipped`, `targeted_muscle_ids[]`, `estimated_duration_min`), derived `next_expected_template_id`.
     * All `Branch` records (`id`, `name`, `template_count` [`2–7`], `completed_cycles_count`, `is_active`).
     * All Standalone `WorkoutTemplate` records (and templates belonging to inactive branches): `id`, `name`, `targeted_muscle_ids[]`, `exercise_count`, `estimated_duration_min`.
   * **Write:**
     * Activate Branch / Deactivate Active Branch (`user_preferences.active_branch_id = branch_id | null`; opens/resumes that Branch's open Cycle — **merely activating or switching a Branch here does NOT break `sequence_intact`**; `sequence_intact` of an old Cycle breaks only when a workout from a different Branch is **committed**, at which point the committed Branch also becomes active).
     * Mark Template as `Skipped` within Active Cycle (sets `status = skipped`, sets `sequence_intact = false`, auto-closes Cycle with `0` Branch Completion Bonus if all templates are now `complete|skipped`).
     * **`Reset Cycle`**: Manually closes current Open Cycle (`0` Completion Bonus) and immediately opens a fresh Open Cycle with all Templates `pending` and `sequence_intact = true`.
     * Delete Branch or Delete Standalone Workout Template (does NOT delete historical Commits).
3. **Interactive Elements**
   * **Active Branch Cycle Controls:**
     * Tap Template row → launch into **View 3** pre-selected (or edit in **View 14**).
     * Template overflow (`⋮`) → `Start Workout`, `Mark Skipped`, `Edit Template`.
     * **`Reset Cycle`** button → confirmation modal warning of `0` Completion Bonus → executes reset.
     * **`Deactivate Branch`** button → sets `active_branch_id = null`.
   * **Branch List Controls:** Tap → edit in **View 15 (Manual Branch Builder)**; overflow (`⋮`) → `Set Active`, `Duplicate`, `Delete`.
   * **Standalone Templates List Controls:** Tap → edit in **View 14**; overflow (`⋮`) → `Start Workout`, `Duplicate`, `Delete`.
   * **Creation Entry Points:** `+ New Branch` (**View 15**), `+ New Workout Template` (**View 14**), `AI Branch Architect` (**View 17**), `Single-Workout Planner` (**View 16**).
4. **UI States**
   * **Loading:** Hydrates Branches, Open Cycle, and Templates from local DB.
   * **Empty:** Valid "No Active Branch" state; if zero Templates/Branches exist, prompts Manual Template Builder, Manual Branch Builder, or AI Branch Architect.
   * **Error:** Prevents deleting the only remaining template below `2` inside a Branch without editing the Branch first (prompts opening Branch Builder).
   * **Success:** Clear separation of Active Branch Cycle state, Inactive Branches, and Standalone Templates.
5. **Sync / Latency Behavior**
   * Fetch once on mount; optimistic local updates for Activate/Deactivate, Skip, Reset Cycle, and Delete. Fully offline.

---

### View 14: Manual Workout Template Builder
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 3.
   * **Entry Points:** `+ New Workout Template` or `Edit Template` from **View 13 (Branches Hub)**, **View 3 (Template Picker)**, or inline from **View 15 (Branch Builder)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Existing `WorkoutTemplate` (when editing) or blank draft template: `id`, `name`, ordered `template_items[]`:
       * Item type: `EXACT_EXERCISE` (`exercise_id`, `canonical_name`) OR `MUSCLE_SLOT` (`major_muscle_id`, optional `sub_region_id`, optional `movement_verb`).
       * `custom_section_title` (optional string shown above canonical exercise name).
       * `target_set_count` (integer `>= 1`), `reactive_goal_min`, `reactive_goal_max`, `warmup_set_count` / `warmup_flags`, `rest_seconds_override` (nullable), `superset_group_id` (nullable).
     * Derived read-only previews: `targeted_major_muscle_ids[]` (all muscles with primary credit `1.0`), `estimated_duration_min` (`Σ(sets × 45s) + Σ(rest) + 2 min/ex`).
   * **Write:**
     * Creates or updates `WorkoutTemplate`.
     * Preserves existing `(Template, muscle)` Session Muscle Baselines for retained muscles; newly added muscles initialize at Tier 0 / global fallback on next run.
3. **Interactive Elements**
   * **Template Name Input:** Required string.
   * **`+ Add Exercise / Muscle Slot` Button:** Opens **View 10 (Exercise Selector Sheet)** in Template Builder mode (allowing either an exact Exercise or an auto-filling Muscle Slot).
   * **Item Row Controls:**
     * Edit `custom_section_title` (renameable section header).
     * Set count stepper, Reactive goal range (`min–max`) inputs, Warmup count/flags toggle, Rest override picker.
     * Link / Unlink Superset Group toggle (pairs adjacent items into a superset).
     * Drag handle to reorder items.
     * Remove item action.
   * **Save Template Button:** Validates and persists `WorkoutTemplate`; returns to caller.
   * **Cancel / Back:** Prompts discard confirmation if unsaved changes exist.
4. **UI States**
   * **Loading:** Loads existing Template + referenced Exercise metadata locally.
   * **Empty (New Template):** Zero items; prompts adding first Exercise or Muscle Slot; Save disabled until `name` is non-empty and `>= 1` item exists.
   * **Error:** Validation error if `reactive_goal_min > reactive_goal_max`, `target_set_count < 1`, or empty name. If a referenced Exercise was previously hidden, keeps it valid with a `"Hidden in Quick Search"` badge.
   * **Success:** Live derived Targeted Muscle list and duration estimate update on every item edit.
5. **Sync / Latency Behavior**
   * Purely local state during editing; atomic DB write on Save.

---

### View 15: Manual Branch Builder
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 3, Section 5.4 (Mid-Cycle Edits).
   * **Entry Points:** `+ New Branch` or `Edit Branch` from **View 13 (Branches Hub)**, or `Open in Manual Branch Builder` from **View 17 (AI Branch Architect)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * `Branch` record (when editing) or new draft: `id`, `name`, ordered `template_ids[]` (strict constraint: **`2–7` Workout Templates**), `per_muscle_focus_overrides` (optional map of `muscle_id → focus_priority`).
     * Available `WorkoutTemplate` catalog to attach.
     * Derived live previews across the selected `2–7` templates:
       * **9-Muscle Nonagon Skill Graph** projected distribution: each muscle's projected cycle stimulus share normalized relative to its target share $T_m$ ($N_m = \min((P_m / T_m),\; 2.0)$, using canonical default shares Legs `18%`, Back `16%`, Chest `13%`, Shoulders `12%`, Cardio `12%`, Core `8%`, Triceps `8%`, Biceps `8%`, Forearms `5%` or user-edited overrides).
       * **Sub-Region Balance Preview** per major muscle group against target shares.
       * **Automated Balance Suggestions** (deterministic warnings for under-targeted muscles/sub-regions or Push/Pull & Posterior/Quads ratios).
   * **Write:**
     * Creates or updates `Branch`.
     * Mid-Cycle Edit Rule: If editing the currently active Branch with an Open Cycle, adding a Template adds it to the Open Cycle as `pending`; removing a Template removes it from the Open Cycle (triggering Cycle completion check if remaining templates are all `complete|skipped`).
3. **Interactive Elements**
   * **Branch Name Input:** Required string.
   * **Ordered Template List (`2–7` slots):** Drag to reorder (defines `sequence_intact` order), tap to edit in **View 14**, remove from Branch.
   * **`+ Add Existing Template` / `+ Create New Template`:** Attaches a template (disabled when count reaches `7`).
   * **Per-Muscle Focus Overrides Control:** Optional selector to tag focus muscles (e.g., *"Focus on Arms"*).
   * **Balance Preview & Suggestions Panel:** Inspect Nonagon & Sub-Region breakdown; tap a suggestion to jump to adding/editing a Template.
   * **Save Branch** / **Save & Set Active** buttons.
4. **UI States**
   * **Loading:** Hydrates attached templates and computes balance preview locally.
   * **Empty (New Branch):** `0` templates attached; displays requirement `"Add between 2 and 7 Workout Templates"` with Save disabled until `2 <= count <= 7`.
   * **Error:** Validation blocks saving if `< 2` or `> 7` templates or empty Branch name.
   * **Success:** Live Nonagon, Sub-Region Balance, and automated suggestions recalculate dynamically as templates are added/edited/removed.
5. **Sync / Latency Behavior**
   * Local synchronous/fast-async balance computation on template list changes; atomic DB write on Save. Fully offline.

---

### View 16: Competing Single-Workout Planner (Local + Gemini)
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 3, Edge Case 9 (Gemini Failures / Offline Mid-Plan).
   * **Entry Points:** `Plan with AI / Local` from **View 3 (Workout Template Picker)** or **View 13 (Branches Hub)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * User planning inputs: `catalog_scope` (`ENABLED_ONLY` | `FULL_CATALOG_AND_WEB`), optional `target_duration_min`, optional `focus_muscles[]`, `effort_slider` (`0–10`), `locked_exercise_ids[]`, `refinement_prompt` (text).
     * Local Deterministic Plan output: ordered planned exercises/sets/targets chosen strictly by Neglect (`A_m / C_m`), Freshness (`C_m - A_m`), active Injury exclusions, and Deload scaling + `estimated_duration_min` (`Σ(sets × 45s) + Σ(rest) + 2 min/ex`) + rationale tags.
     * Gemini AI Plan output (when online & auth configured): ordered planned exercises/sets/targets (mapping to local catalog IDs or proposing new web-grounded exercises when `FULL_CATALOG_AND_WEB`) + `estimated_duration_min` + rationale.
     * Connectivity & Auth state: `is_online`, `gemini_auth_configured`, `gemini_request_status` (`IDLE | LOADING | SUCCESS | ERROR`), `gemini_error_message`.
   * **Write:**
     * Outbound Gemini Request (only when online & auth configured): sends **anonymized structured summary only** (muscle freshness/neglect ratios, enabled catalog summary, injury/deload flags, user constraints — zero PII or raw logs).
     * `Start as Draft`: Creates standalone `Draft` (`workout_template_id = null`, `effort_slider`) from the chosen plan (creating any new web-grounded Exercises if confirmed by user) → navigates to **View 5**.
     * `Save as Workout Template`: Persists chosen plan as a new `WorkoutTemplate` → optionally opens **View 14** or **View 13**.
3. **Interactive Elements**
   * **Catalog Scope Toggle:** `Enabled Only` vs. `Full Catalog + Web`.
   * **Constraints Bar:** Duration target, Focus muscle filter chips, `Generate / Refresh` trigger.
   * **Side-by-Side Plan Comparison (Local Deterministic vs. Gemini AI):**
     * Per-exercise **Lock Toggle** (locks exercise across rerolls).
     * **`Reroll Unlocked`** action (regenerates unlocked exercises for Local and/or Gemini).
     * **Follow-Up Refinement Input (Gemini):** Natural-language constraint refinement (e.g., `"swap barbell for dumbbells"`).
     * **`Start as Draft`** & **`Save as Template`** actions independently available on **each** plan (Local and Gemini).
   * **Configure Gemini Link *(when unconfigured)*:** Navigates to **View 30 (Settings — Gemini Auth)**.
4. **UI States**
   * **Loading:** Local Deterministic Plan renders immediately (`< 100ms`); Gemini side shows independent loading state with `Cancel` button (Local plan remains immediately usable while Gemini loads).
   * **Empty:** Initial constraints state or immediate auto-generated Local plan on open.
   * **Error (Offline / Invalid Key / Quota / Timeout):** Displays non-blocking inline banner on the Gemini panel with Retry / Settings link; **Local Deterministic Planner remains 100% functional**.
   * **Success:** Both Local Deterministic and Gemini AI plans displayed side-by-side with duration estimates, muscle coverage, lock-and-reroll controls, and 1-tap Draft launch.
5. **Sync / Latency Behavior**
   * Local plan computes synchronously/locally with zero network latency.
   * Gemini plan uses an asynchronous unary structured JSON network request (`20s` timeout, cancellable) validated against local schema before display.

---

### View 17: AI Branch Architect
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 3, Edge Case 9.
   * **Entry Points:** `AI Branch Architect` from **View 13 (Branches Hub)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * User brief: `output_mode` (`BRANCH_SKELETON` [muscle pairings + progression across `2–7` Templates] | `COMPLETE_BRANCH` [Templates + exercises + targets]), `template_count` (`2–7`), `catalog_scope` (`ENABLED_ONLY` | `FULL_CATALOG_AND_WEB`), goal/focus prompt, `refinement_prompt`.
     * Generated `BranchProposal`: `branch_name`, `templates[2..7]` (each with muscle slots or exact exercises, target sets, reactive ranges, estimated duration), derived **Nonagon** & **Sub-Region Balance** preview.
     * `is_online`, `gemini_auth_configured`, `request_status`.
   * **Write:**
     * Outbound Gemini request: anonymized structured summary only (no PII/raw logs).
     * `Open in Manual Branch Builder`: Converts `BranchProposal` into an unsaved draft inside **View 15** for manual editing.
     * `Save & Activate Branch`: Atomically persists generated `WorkoutTemplate`s + `Branch` and sets `active_branch_id`.
3. **Interactive Elements**
   * **Output Mode Selector:** `Branch Skeleton` vs. `Complete Branch`.
   * **Days / Templates Stepper (`2–7`)** & **Catalog Scope Toggle** (`Enabled Only` vs. `Full Catalog + Web`).
   * **Goal & Refinement Prompt Input** + `Generate` / `Refine` button.
   * **Privacy Notice:** Explicit read-only disclosure that only anonymized structured summaries are transmitted.
   * **Proposal Preview Actions:** `Open in Manual Branch Builder` (**View 15**), `Save & Activate Branch` (**View 13**), `Discard`.
4. **UI States**
   * **Loading:** Cancellable request progress indicator while Gemini generates structured proposal.
   * **Empty:** Prompt configuration form before first generation.
   * **Error (Offline / Auth / Quota / Invalid Schema):** Inline error banner explaining failure, with Retry, Settings link (**View 30**), and fallback button to **View 15 (Manual Branch Builder)**.
   * **Success:** Validated `2–7` template Branch Skeleton or Complete Branch with projected Nonagon/Sub-Region balance ready to refine, edit manually, or save.
5. **Sync / Latency Behavior**
   * Asynchronous unary network call to Gemini (`20s` timeout); local post-validation and balance computation; atomic local DB write on save.

---

## Group D: Data Lab, Workout History & External Import Spoke

### View 18: Data Lab Overview
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 6.
   * **Entry Points:** Spoke navigation from **View 1 (Today Hub)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Pinned & Saved `CustomChartConfig[]` + derived time-series data.
     * **9-Muscle Nonagon Skill Graph** data (`muscle_id`, `capacity_42d`, `actual_capacity_share`, `target_capacity_share` [$T_m$, editable summing to `100%`], `nonagon_normalized_score` [$N_m = \min((C_m / \sum C) / T_m,\; 2.0)$], `population_floor_ratio` if Age/Sex set, `active_threshold_met` boolean, Push/Pull & Posterior/Quads informational balance cues).
     * **Dual-Layer Body Heatmap** data (`muscle_id`, `capacity_42d`, `acute_7d`, `freshness`, `neglect_ac_ratio`, `cold_start`, `injury_flagged`, `user_preferences.stick_figure_mode`).
     * **Exercise Contribution Graph** data (`local_date`, `commit_count`, `daily_systemic_load`, `daily_xp_awarded`, `recovery_window_types[]`) + `archived_rewinds_count`.
     * **Auto-Mined Insights** list: `insight_id`, `title`, `summary`, `bucket_a_n`, `bucket_b_n`, `metric_delta` — strictly gated so only insights with `N >= 10` commits per bucket are returned.
   * **Write:**
     * Toggle `pinned` on Custom Charts; dismiss/acknowledge individual Insights (optional local UI state).
3. **Interactive Elements**
   * **Muscle Selection (on Nonagon or Body Heatmap):** Tap any of the 9 Major Muscle Groups → opens **View 19 (Muscle Group Deep-Dive)** for that `muscle_id`.
   * **Body Heatmap Layer Switcher:** Toggle view between Capacity / Freshness / Neglect overlays.
   * **Exercise Contribution Graph Controls:** Tap any day cell (`local_date`) → opens **View 21** filtered to that date (or **View 22** if 1 commit); tap **`Past Quarterly Rewinds`** link → opens **View 27** / Rewind Archive.
   * **Custom Charts Controls:** `+ New Custom Chart` → **View 20**; tap existing chart → **View 20** (edit); toggle `Pin to Today`.
   * **Navigation Shortcuts:** `Workout History` (**View 21**), `Manage Recovery Windows` (**View 25**).
4. **UI States**
   * **Loading:** Per-widget loading placeholders while derived analytics cache computes/hydrates.
   * **Empty:**
     * Zero commits → Cold-Start Nonagon/Heatmap, empty Contribution Graph, zero Insights with explicit threshold hint (`"Insights unlock once buckets reach 10+ commits"`).
     * `< 10` commits/bucket → Insights panel shows progress toward the `N >= 10` gate rather than noisy findings.
   * **Error:** Per-module inline error with Retry without failing the entire overview screen.
   * **Success:** All whole-body analytics, pinned charts, contribution graph, and gated insights rendered in user's active unit system.
5. **Sync / Latency Behavior**
   * Runs after **Lazy Catch-Up Pass** (if pending); hydrates once on screen focus from local derived-metrics cache; background-refreshed after Commit, Amend, Hard Delete, Import, Recovery Window update, or Unit Toggle. Fully offline.

---

### View 19: Muscle Group Deep-Dive (with Per-Exercise Sub-Tab & Calibration Inspector)
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 6, Section 2.2, Section 2.4.
   * **Entry Points:** `Open Muscle Deep-Dive` from the **Canonical Sub-Region Overlay** (opened from **View 1 Today Hub** or **View 26 Character Sheet**), or direct muscle tap from **View 18 (Data Lab Overview)** / **View 12 (Debrief)**.
2. **Data Requirements (Read/Write)**
   * **Read (Muscle Overview Tab):**
     * Selected `muscle_id` (1 of 9 canonical groups), `capacity_42d`, `acute_7d`, `freshness`, `neglect_ac_ratio`, `cold_start_sessions_count` (`< 6`), `active_injury_window` (nullable).
     * **Hero Combination Chart Series** (view-time normalized with raw toggle): `MSI_m` (`timestamp`/`local_date`, `value`), Weekly Capacity (`C_m`), Volume, Effort, plus optional **`Bodyweight_eff` overlay** series.
     * **Strength-Endurance Decay Curve:** Reference Exercise curve $A(R) = A_{1,e} \cdot R^{-k_e}$ strictly bounded to **`R ∈ [1, 30]`** + recent actual set scatter points (logged sets with `R > 30` excluded from `k_e` / `s_{e,m}` curve fitting).
     * **Sub-Region Balance Data:** For selected window (`7d` | `42d` | `Season`), each canonical sub-region's `target_share_pct` (user-editable, summing to `100%`) vs. `actual_share_pct` and `L1_error`. *(For Cardio/Engine: Intensity Zones `Z2`, `Z3–4`, `Z5` derived from $\rho$ + weekly stamina fill.)*
     * **Top 3 Contending Reference Exercises (rolling 13-week window):** `exercise_id`, `canonical_name`, `qualifying_session_count`, `total_working_sets`, `is_current_reference`, `is_manual_override`, `hysteresis_margin_needed` (`+2` sessions rule).
     * **Exercise Rotation Mix:** Breakdown of stimulus share by exercise over selected window.
     * **L/R Asymmetry Card:** Aggregate left-vs-right reactive delta across unilateral split sets for this muscle.
     * **Workout Density Trend:** `Effective Working Tonnage ÷ (elapsed_minutes + 0.75)` across sessions targeting this muscle.
     * **Top Exercises List + Search:** Exercises crediting this muscle (`primary` and `secondary`) with session count & latest `A_{1,e}`.
   * **Read (Per-Exercise Detail Sub-Tab):**
     * Selected `exercise_id`, active `ExerciseVersion`, Pinned Tuple selector, PR Table (`1RM–15RM` / best Anchor per integer Reactive), Est. 1RM & Volume trend, historical commits list for this exercise, Version History.
   * **Read (Calibration Inspector Drawer/Sub-View):**
     * Current `MSI_m`, current Reference Exercise (`is_manual_override`), per-exercise `s_{e,m}`, `k_e`, `session_count`, active clamp band (`±15%` for sessions `1–5`, `±5%` for `6+`), last calibration delta.
   * **Write:**
     * Edit Sub-Region Target Shares (must sum to `100%`; optional `Reset to Biomechanical Defaults`).
     * Manual Reference Exercise Override in Calibration Inspector: Re-anchors Reference Exercise (`r → r'`), executes continuity rescaling (`s'_{e,m} = s_{e,m} / s_{r',m}`, `MSI'_m = MSI_m · s_{r',m}`), and triggers derived chart recomputation.
     * Clear Manual Reference Override (returns to automatic 13-week `+2` hysteresis rule).
3. **Interactive Elements**
   * **Muscle Switcher:** Switch among the 9 Major Muscle Groups in place.
   * **Hero Chart Controls:** Metric toggles (`MSI`, `Weekly Capacity`, `Volume`, `Effort`), **`"Overlay Bodyweight"`** 1-tap toggle, `View-Time Normalized` vs. `Raw` toggle, Timeframe selector (`42d`, `90d`, `Season`, `1Y`, `All`).
   * **Sub-Region Balance Controls:** Window tabs (**`7d`** | **`42d`** | **`Season`**), `Edit Target Shares` modal/drawer trigger.
   * **Sub-Tabs for Top Exercises + Search:** Switch between `Muscle Overview`, top individual exercises, or search any exercise for this muscle to inspect Per-Exercise Detail.
   * **Calibration Inspector Trigger:** Opens Calibration Inspector drawer/sub-view to inspect `s_{e,m}` / `k_e` or set/clear Manual Reference Override.
   * **Pinned Tuple Filter (Per-Exercise Sub-Tab):** Filters PRs/trends to a specific Pinned Tuple.
4. **UI States**
   * **Loading:** Async derivation placeholders for Hero Chart, Decay Curve, and Density series.
   * **Empty:**
     * Muscle in Cold Start (`< 6` sessions) → displays Cold Start status, population reference floor cue (if Age/Sex configured), and suppressed neglect warnings.
     * Zero unilateral split sets → L/R Asymmetry Card displays empty state (`"No unilateral L/R sets logged yet"`).
     * Zero bodyweight records → `"Overlay Bodyweight"` toggle prompts 1-tap entry (**View 4**) or disables with hint.
   * **Error:** Sub-Region Target Share editor blocks Save unless percentages sum strictly to `100%`.
   * **Success:** Synchronized view-time normalized charts, decay curve, sub-region balance, contenders, and drill-down exercise tabs.
5. **Sync / Latency Behavior**
   * Derived charts compute asynchronously in local worker on open or timeframe/normalization toggle; Reference Exercise override triggers immediate local continuity rescale and chart refresh. Fully offline.

---

### View 20: Custom Chart Builder
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 6.
   * **Entry Points:** `+ New Custom Chart` or edit action on an existing chart from **View 18 (Data Lab Overview)** or **View 1 (Today Hub)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Existing `CustomChartConfig` (when editing) or blank config: `id`, `title`, `axis_mode` (`SINGLE | DUAL`), `primary_series` (`metric`, `scope_type: WHOLE_BODY|MUSCLE|EXERCISE`, `scope_id`, `pinned_tuple_key`), `secondary_series` (nullable, same schema), `timeframe`, `use_view_time_normalized` (boolean), `pinned_to_today` (boolean).
     * Allowed Metric Enum: `MSI | Capacity | Est_1RM | Raw_Weight_Reps | Volume | Bodyweight | Sentiment | Density | XP`.
     * Computed preview series points for configured metrics.
   * **Write:**
     * Creates, updates, or deletes `CustomChartConfig` (updates Today Hub pinned list if `pinned_to_today` changed).
3. **Interactive Elements**
   * **Chart Title Input.**
   * **Axis Mode Toggle:** `Single Axis` vs. `Dual Axis`.
   * **Primary Series Selectors:** Metric dropdown, Scope selector (Whole Body / Muscle / Exercise + Pinned Tuple as valid for chosen metric).
   * **Secondary Series Selectors *(visible when Dual Axis)*:** Same controls for Y2 axis.
   * **Timeframe Selector** & **Normalized vs. Raw Toggle**.
   * **`Pin to Today Hub` Toggle**.
   * **Save** / **Delete** / **Cancel** buttons.
4. **UI States**
   * **Loading:** Recomputes live chart preview asynchronously whenever metric/scope/timeframe changes.
   * **Empty:** Preview displays `"No data points in selected timeframe"` when series is empty.
   * **Error:** Validates incompatible scope-metric pairs (e.g., `Est. 1RM` requires an Exercise scope; `MSI` requires a Muscle scope) and enforces non-empty title before Save.
   * **Success:** Live preview accurately reflects final rendered series; Save persists and updates Data Lab & Today Hub.
5. **Sync / Latency Behavior**
   * Local async preview query debounced (`150ms`) on configuration change; atomic local DB write on Save.

---

### View 21: Workout History Feed & Calendar View
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 6.
   * **Entry Points:** Spoke navigation from **View 1**, Contribution Graph day-cell tap, `Copy Commit` picker mode from **View 3**, or Data Lab Overview.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Reverse-chronological paginated list of finalized `Commit` summaries: `id`, `local_date`, `utc_offset_minutes`, `segment_count`, `origin_summary` (derived from `CommitSegment.origin_type`: `TEMPLATE | BLANK | AI | COPY | RETRO | IMPORT` + `template_name` if `TEMPLATE`, e.g., `"Push A"`, `"Blank"`, `"Push A + Blank"`), `branch_name`, `targeted_muscle_ids[]`, `completed_sets_count`, `total_xp_awarded`, `pr_count`, `capacity_high_count`, `overall_sentiment`, `recovery_mode_tags[]`, `has_pending_lootbox` (boolean: any finalized segment with `lootbox_opened == false`). *(Any `PENDING_DEBRIEF` segment is finalized first by Lazy Catch-Up before History renders.)*
     * Calendar month grid aggregates (when Calendar toggle active): per-`local_date` commit counts + active `RecoveryWindow` date bands.
     * Filter state: `muscle_id`, `exercise_id`, `branch_id`, `template_id`, `origin_type`, `recovery_mode`, `date_range` (or single `local_date`).
   * **Write:** None directly (mutations happen in child views 22, 23, 24, 25).
3. **Interactive Elements**
   * **View Mode Toggle:** `Feed List` vs. `Calendar`.
   * **Filter Chips:** Muscle, Exercise, Branch/Template, Origin Type, Recovery Mode, Date Range, `Clear Filters`.
   * **Commit List Row / Calendar Day Cell:**
     * Normal mode → navigates to **View 22 (Commit Detail)** (if Calendar day has multiple commits across timezones, lists that day's commits to choose from).
     * `Copy Commit` picker mode (from View 3) → selects Commit and clones its ordered `CommitSection`/`CommitExercise`/`CommitSet` structure into a new standalone Draft on **View 5**.
   * **`+ Log Past Workout` Action:** Opens **View 23 (Retroactive Workout Logger)**.
   * **`Import from External` Action:** Opens **View 24 (FitNotes Import Wizard — `.fitnotes` & CSV)**.
   * **Recovery Windows Shortcut:** Opens **View 25 (Recovery Window Manager)**.
4. **UI States**
   * **Loading:** Initial page skeleton + pagination footer loader on scroll (or month switch in Calendar).
   * **Empty:**
     * Zero total commits → prompts starting a workout, logging a past workout, or importing FitNotes (`.fitnotes` or CSV).
     * Zero filter matches → prompts `Clear Filters`.
   * **Error:** Inline retry banner on local query error.
   * **Success:** Smooth reverse-chronological feed or month calendar strictly keyed by immutable `local_date`.
5. **Sync / Latency Behavior**
   * Cursor-paginated local queries (`30` commits/page); Calendar queries lightweight monthly projection. Refreshes reactively on return from Amend, Delete, Retroactive Log, or Import. Fully offline.

---

### View 22: Commit Detail & Amend (`git commit --amend`) View
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 6, Section 5.2 (Retroactive Cascade), Edge Case 4 (Closed Season Amend).
   * **Entry Points:** Tap any Commit from **View 21 (Workout History)** or **View 1 (Contribution Graph)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Full `Commit` container: `id`, `local_date`, `timestamp_utc`, `utc_offset_minutes`, `iana_zone_id`, `season_id`, `is_closed_season` (boolean), `total_elapsed_duration_ms`, `note`, `has_pending_lootbox` (boolean).
     * Ordered `CommitSegment[]` (1 segment normally; 2+ when additional workouts were appended on the same `local_date` & timezone): `segment_id`, `segment_index`, `origin_type` (`TEMPLATE | BLANK | AI | COPY | RETRO | IMPORT`), `workout_template_id`, `branch_id`, `cycle_id`, `effort_slider`, `overall_sentiment`, `elapsed_duration_ms`, `template_completion_status`, `finalization_status` (`FINALIZED`), `lootbox_opened`.
     * Ordered `CommitSection[]` → `CommitExercise[]` → `CommitSet[]` per segment: `is_superset_group`, `sort_order`, `exercise_id`, `exercise_version_id`, `canonical_name_snapshot`, `custom_section_title`, `rest_seconds_used`, `rir_feedback`, `is_cut_short`, `was_swapped`, raw inputs (`Anchor`, `Reactive`, `L/R`, `Pinned`), `station_snapshot`, `effective_load`, `attributes`, `note`, frozen `set_stimulus`, `pr_flags`.
     * Frozen Metrics: `session_muscle_loads`, `session_systemic_load`, `% of Expected`, `capacity_high_flags`, `workout_density`.
     * Associated `LedgerEntry[]` (initial Commit/Segment awards + any prior Amend delta entries).
   * **Write:**
     * **`Copy to Today`**: Creates new standalone `Draft` (`origin_type = COPY`, `workout_template_id = null`) cloned from this Commit's frozen `CommitSection`/`CommitExercise`/`CommitSet` order → navigates to **View 5** (if an active Draft already exists, prompts conflict warning before replacing).
     * **`git commit --amend` (Save Changes):**
       1. Persists modified sets, raw inputs, attributes (including manual `[F]` overrides), notes, per-exercise RIR (without mutating `[F]`), sentiment, or commit note.
       2. Recomputes affected segment/commit Stimulus, PRs, Session Loads, and XP.
       3. If the edit flips a segment's Template Completion across its threshold (`>= 80%` or `>= 50%` Deload) on a commit dated `>= active_cycle.started_local_date`, recomputes that **Cycle's Template state (`pending ↔ complete`) and `sequence_intact` flag** (and any affected Sequential / Branch Completion bonuses).
       4. Appends **delta `LedgerEntry` rows** (e.g., `-45 XP` or `+15 XP`); does NOT rewrite unrelated later commits' frozen XP.
       5. Recalculates Displayed Levels immediately (including **downward** level drops). If `is_closed_season == true`, updates **Lifetime XP & Lifetime Level ONLY** (never reopens closed Seasonal Levels or mutates archived Quarterly Rewinds) and surfaces `"Historical Season — Lifetime XP updated"`.
       6. Recomputes derived analytics (42d Capacity, charts, calibration) forward deterministically from `commit.local_date` and enqueues Google Drive backup.
     * **`Delete Commit`:** **Hard deletes** the `Commit` and all child `CommitSegment` / `CommitSection` / `CommitExercise` / `CommitSet` records, appends reversing delta `LedgerEntry` rows (preserving append-only ledger integrity and strict XP/Level sync including downward drops; respects Closed Season rule), recalculates Cycle Template state & `sequence_intact` (if `local_date >= active_cycle.started_local_date`), recomputes derived analytics forward, and enqueues Google Drive backup.
3. **Interactive Elements**
   * **Read Mode Actions:**
     * **`View Debrief / Replay Loot Chest`** → opens **View 12 (Post-Workout Debrief & Loot Chest)** in finalized read-only mode for XP (displays frozen Workout Diff, Capacity %, Sub-Region shift, Calibration Diff, Loot Chest replay with per-segment switcher if multi-segment, and an **`Amend Commit`** entry point; if `has_pending_lootbox == true`, viewing the reveal marks `lootbox_opened = true`).
     * **`Copy to Today`** → creates Draft → **View 5**.
     * **`git commit --amend`** → toggles inline Edit Mode (allows adding/editing/deleting sets, editing attributes, notes, RIR, sentiment, commit note).
     * **`Delete Commit`** → opens destructive confirmation dialog explaining permanent hard delete, XP/Level & Cycle recalculation → executes hard delete and returns to **View 21**.
   * **Edit (`--amend`) Mode Actions:**
     * Inline set editors (reusing View 7 input controls), `+ Add Set`, `+ Add Exercise` (**View 10**), `Save Amend`, `Cancel Amend`.
4. **UI States**
   * **Loading:** Hydrates full Commit + Sets + Ledger; shows progress state during `Save Amend` or `Delete` forward recomputation.
   * **Empty:** N/A (a Commit always has `>= 1` set; saving an Amend that removes all sets is blocked—prompts `Delete Commit` instead).
   * **Error:**
     * Removing all sets in Amend mode → inline validation error (`"A Commit must contain at least 1 set — use Delete Commit instead"`).
     * `Copy to Today` while another Draft is active → conflict dialog (`Resume Existing Draft` vs. `Discard Existing & Copy`).
   * **Success:** Clear display of frozen Commit metrics and Ledger history; on Closed Season Amend, explicitly displays `"Historical Season — Lifetime XP updated"` notice.
5. **Sync / Latency Behavior**
   * Fetched once on open; Amend/Delete executes atomically on local DB followed by background forward-recomputation of derived analytics cache; enqueues async Google Drive backup. Fully offline.

---

### View 23: Retroactive Workout Logger (`+ Log Past Workout`)
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 6, Section 5.2, Edge Case 4 (Closed Season).
   * **Entry Points:** `+ Log Past Workout` from **View 21 (Workout History)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Target `local_date` (default: yesterday or selected Calendar date; cannot be in the future), `is_closed_season` (derived from `local_date`), optional `start_time_local`, optional `elapsed_duration_min` (for Workout Density), optional `workout_template_id`, `effort_slider` (`0–10`), `overall_sentiment`, `note`.
     * Staged past sets list (built manually or from a Template; omits Foreground Service live timers).
   * **Write:**
     * **Immediate Finalization on Save:** Because per-exercise RIR, overall sentiment, and notes are entered directly inside this form, tapping `Save Past Commit` atomically creates AND **finalizes immediately** (`finalization_status = FINALIZED`, bypassing `PENDING_DEBRIEF`): persists `Commit` + `CommitSegment` (`origin_type = RETRO`, `lootbox_opened = true` if closed season or `false` if current season) + `CommitSection` / `CommitExercise` / `CommitSet` with floating `local_date` and ordered synthetic intra-day timestamps (`timestamp_utc` + `utc_offset_minutes`), running Capacity, Calibration, PR, and XP engines once atomically.
     * Applies Retroactive Cascade & Cycle Protection rules:
       * If `local_date` is in a **Closed Season**, credits Lifetime XP & updates derived analytics only (`"Historical Season — Lifetime XP updated"`), never modifying closed Seasonal Levels or archived Rewinds.
       * **Prior-Cycle Protection:** If `local_date < active_cycle.started_local_date` (dated before the current Cycle began), MUST **NOT** alter the current active Cycle's Template statuses (`pending`/`complete`/`skipped`) or `sequence_intact` flag.
       * If `local_date` is in the Current Season AND `>= active_cycle.started_local_date`, updates current Seasonal & Lifetime XP/Levels and active Cycle state (if linked to an active Branch Template), recomputing derived analytics forward deterministically.
3. **Interactive Elements**
   * **Date Picker (`local_date`):** Selects past date (displays Closed Season badge when applicable).
   * **Duration Input (optional):** Manual elapsed minutes for Density calculation (`+ 0.75` min rule).
   * **Load from Template Control (optional):** Pre-fills exercises/sets from a `WorkoutTemplate`.
   * **Exercise & Set Builder:** Add exercises (**View 10**), add/edit/delete sets (arbitrary non-negative integer reps), attributes, RIR, overall sentiment, commit note.
   * **`Save Past Commit` Button:** Validates `>= 1` set, commits and finalizes immediately, and navigates to **View 22 (Commit Detail)** (for closed seasons) or **View 12 (Finalized Loot Chest Reveal)** (for current season, setting `lootbox_opened = true` once viewed).
   * **Cancel:** Prompts discard if unsaved entries exist.
4. **UI States**
   * **Loading:** Progress indicator during commit + forward derived-analytics recomputation.
   * **Empty:** Blank exercise list with `+ Add Exercise` and `Load from Template`; Save disabled until `>= 1` set exists.
   * **Error:** Blocks future `local_date` selection; inline validation for invalid set metrics.
   * **Success:** Confirms commit creation and displays Closed Season notice when applicable.
5. **Sync / Latency Behavior**
   * Purely local; atomic write + deterministic forward recomputation; enqueues Google Drive backup. Does NOT interfere with any currently active/paused live Draft for today.

---

### View 24: FitNotes Import Wizard — `.fitnotes` SQLite Backup & CSV (`Import from External`)
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 6, Edge Cases 5 & 6, Section 5.6 (Import Fidelity).
   * **Entry Points:** `Import from External` from **View 21 (Workout History)** or **View 30 (Settings)**.
   * **Dual-Format Requirement:** MUST handle **both** FitNotes' native **`.fitnotes` SQLite backup** (single-file database such as `training_data/henry.fitnotes`) AND **FitNotes CSV exports** (Workout CSV and/or Body Tracker CSV).
2. **Data Requirements (Read/Write)**
   * **Read (Step 1 — Format & File Selection):**
     * Selected source mode: **`FitNotes Backup (.fitnotes SQLite)`** (single file containing workouts, embedded bodyweight, and rich metadata) OR **`FitNotes CSV Exports`** (Workout CSV and/or Body Tracker CSV).
     * Parsed summary metadata: workout date range, total exercises, total sets, embedded bodyweight rows, plus explicit count of **non-bodyweight body tape measurement rows** detected (`Measurement`/`MeasurementRecord` in `.fitnotes` or non-bodyweight rows in Body Tracker CSV — strictly ignored).
     * Additional `.fitnotes`-exclusive fields detected and preserved when present: real workout start/end timestamps (`WorkoutTime` → actual elapsed duration & Density), workout-level notes (`WorkoutComment`), per-set/exercise comments (`Comment`), exercise setup notes / default rest overrides / weight increments (`exercise`), and superset groupings (`WorkoutGroup` / `WorkoutGroupExercise`).
   * **Read/Write (Step 2 — Exercise Mapping & Consolidation):**
     * Distinct imported exercise names (with FitNotes `Category` hints when present) + auto-matched canonical catalog `Exercise` (by name/synonym), match confidence (`EXACT | SYNONYM | UNMATCHED`), and Soft Canonical Name Consolidation suggestions.
     * User mapping decisions: map to existing `Exercise`, create new custom `Exercise` (inline via **View 29**, pre-filled with `.fitnotes` notes/rest/increment if available), or skip.
   * **Read/Write (Step 3 — Deduplication & Warmup Review):**
     * Deduplication preview (identical across `.fitnotes` and CSV) via set-bag fingerprinting `(local_date, canonical_exercise, raw_weight, reps)`: count of duplicate commits/sets automatically skipped.
     * Inferred `[W]` Warmup sets (`< 65%` of session top weight for that exercise on that date): user-editable toggles (bulk accept or per-set override) before Capacity/XP replay.
   * **Write (Step 4 — Batch Replay Execution):**
     * Single atomic background transaction replaying and **finalizing** imported workouts immediately inside the batch replay (`origin_type = IMPORT`, `finalization_status = FINALIZED`, `lootbox_opened = true`) & bodyweight entries chronologically:
       * CSV sessions receive floating `local_date` + ordered synthetic intra-day timestamps; `.fitnotes` sessions use real `WorkoutTime` timestamps when present (falling back to synthetic intra-day timestamps when absent), and preserve `WorkoutComment`, `Comment`, `WorkoutGroup` supersets, and optional exercise setup notes/rest overrides.
       * Preserves `100%` of comments/sets; strictly ignores non-bodyweight body tape measurements.
     * Silently populates Lifetime Levels, historical Capacity/Calibration curves, Cold-Start skip (when `>= 6` sessions exist per muscle), and **current-quarter Seasonal Level** — strictly suppressing per-commit Loot Chest animations and retroactive past Quarterly Rewinds.
   * **Read (Step 4 — Import Summary Card):**
     * `source_format` (`FITNOTES_SQLITE | FITNOTES_CSV`), `imported_commits_count`, `imported_sets_count`, `imported_comments_count`, `imported_bodyweight_count`, `imported_timed_sessions_count` (from `.fitnotes` `WorkoutTime`), `skipped_duplicates_count`, `ignored_non_bodyweight_rows_count`, `muscles_exiting_cold_start[]`, resulting `lifetime_athlete_level` & `current_seasonal_athlete_level`.
3. **Interactive Elements**
   * **Step 1:** Format selector (`Pick .fitnotes Backup File` OR `Pick FitNotes Workout CSV` / `Pick FitNotes Body Tracker CSV`), `Next`.
   * **Step 2:** Per-exercise Mapping Dropdown / Search (**View 10**), `+ Create New Exercise` (**View 29**), Consolidation quick-actions, `Back`, `Next`.
   * **Step 3:** Expandable duplicate summary, Warmup inference review list with toggle checkboxes (`Include as Warmup [W]`), `Back`, **`Start Import`**.
   * **Step 4:** Progress indicator (`Parsing` → `Deduplicating` → `Replaying X / N Commits` → `Finalizing Analytics`) with `Cancel` (rolls back transaction safely), followed by **Import Summary Card** with **`Done`** → navigates to **View 21 (Workout History)**.
4. **UI States**
   * **Loading:** File/SQLite inspection progress in Step 1; deterministic step/percentage progress during Step 4 batch replay (may process 2+ years / 500+ commits).
   * **Empty:** Step 1 disables `Next` until a valid `.fitnotes` backup or at least one valid CSV file is selected. If 100% of rows are duplicates, Step 3 displays `"All rows already imported"` and disables `Start Import`.
   * **Error:** Corrupted/unreadable SQLite file, missing required FitNotes tables (`training_log`/`exercise`), or malformed CSV headers/rows show explicit diagnostic details without mutating local DB. Failed transaction rolls back cleanly.
   * **Success:** Concise single **Import Summary Card** confirming zero lost comments/sets and exact counts.
5. **Sync / Latency Behavior**
   * All parsing (SQLite read-only inspection or CSV streaming) and batch replay run on an offline background worker with live progress updates to the Wizard UI; atomic DB commit ensures all-or-nothing integrity; enqueues a single Google Drive snapshot backup upon completion.

---

### View 25: Recovery Window Manager (Modal / Screen)
1. **Purpose & Entry Points**
   * **CUJs Served:** Section 2.1 (Recovery Mode Matrix), CUJ 6, Today Hub.
   * **Entry Points:** Active Recovery Banner on **View 1 (Today Hub)**, Recovery Shortcut on **View 18 (Data Lab)** or **View 21 (History)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Active & historical `RecoveryWindow[]`: `id`, `type` (`DELOAD | INJURY | VACATION`), `start_local_date`, `end_local_date` (nullable for open-ended Injury), `target_muscle_ids[]`, `target_exercise_ids[]`, `checkin_reminder_14d` (boolean for Injury), `note`.
     * Read-only system-derived `Layoff Re-Entry` status (`is_active`, `qualifying_idle_days`, `reentry_ramp_days_remaining` out of 14d).
   * **Write:**
     * Create / Edit / End / Delete `RecoveryWindow`:
       * **Deload:** Whole-body, default `7 days` auto-expire (editable end date). Holds `B_{t,m}` & `C_m` flat while `A_m` decays; scales targets `-40%` sets / `-10%` Anchor; lowers Template completion threshold to `>= 50%`; preserves Streak.
       * **Injury / Tweak:** Scoped to `>= 1` Major Muscle Group and/or Exercise; persists until user explicitly clears (optional `14d` check-in prompt). Excludes flagged muscle(s) from baselines, Neglect, Overload prompts, Well-Rounded checks, and Template completion checks; enables swap suggestions.
       * **Vacation:** Whole-body explicit `start_local_date` & `end_local_date`; retroactive start allowed up to `7 days` prior to today. Freezes `C_m`/`A_m` decay and Streak decay; warns if duration `>= 42 days` (which triggers automatic biological Layoff Re-Entry).
     * Triggers deterministic recomputation of derived analytics (`C_m`, `A_m`, Freshness, Neglect, Streak) from `min(old_start, new_start)`.
3. **Interactive Elements**
   * **Active Windows List:** Edit dates/scope, **`Clear / End Now`** action (especially for persistent Injuries).
   * **`+ Start Deload` Form:** Duration/end-date picker (pre-filled `7d`), behavioral summary preview, Save.
   * **`+ Flag Injury / Tweak` Form:** Multi-select Muscles and/or Exercises, optional `14-day check-in prompt` toggle, optional note, Save.
   * **`+ Log Vacation` Form:** Start & End `local_date` pickers (start clamped to `>= today - 7d`), duration warning if `>= 42d`, Save.
   * **Past Windows History List:** View or delete historical Recovery Windows.
4. **UI States**
   * **Loading:** Hydrates windows from local DB; brief recompute indicator on Save/Delete.
   * **Empty:** Displays `"No active Recovery Windows"` with 1-tap creation actions for Deload, Injury, and Vacation.
   * **Error:** Blocks Vacation `start_local_date` older than `7 days` ago; blocks `end_local_date < start_local_date`; blocks Injury with zero muscles/exercises selected.
   * **Success:** Lists active windows with clear scope and rule summaries; updates Today Hub & Active Workout immediately.
5. **Sync / Latency Behavior**
   * Deload auto-expiration, Injury `14d` check-in flags, and `Layoff Re-Entry` (`>= 42d` idle) detection are evaluated deterministically during the **Lazy Catch-Up Pass on app open** (§0.2). Manual edits perform an atomic local DB write + background recomputation of derived EWMAs/Contribution Graph bands; enqueues Google Drive backup. Fully offline.

---

## Group E: Character Sheet & Quarterly Rewind Spoke

### View 26: Character Sheet (with Canonical Sub-Region Overlay)
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 6, CUJ 7, CUJ 8, Section 4 (Gamification Rules).
   * **Entry Points:** Spoke navigation or Character summary tap from **View 1 (Today Hub)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * **Athlete Hero Header:** `seasonal_level`, `seasonal_xp`, `seasonal_xp_to_next`, `lifetime_level`, `lifetime_xp`, `lifetime_xp_to_next`, `current_season_id`, `effective_streak`, `free_rest_days_allowed` (`1–3` derived from 42d cadence), `free_rest_days_remaining` (`0..free_rest_days_allowed`), `streak_status` (`ACTIVE | DECAYING | FROZEN_RECOVERY | RESET`), active Multipliers (`well_rounded_bonus` `+0.05..+0.15`, `overload_momentum_bonus` `+0.05`, `combined_multiplier` capped at `1.20×`), `cardio_weekly_stamina_fill`.
     * **9-Muscle Skill Grid:** All 9 canonical Major Muscle Groups (`muscle_id`, `seasonal_level`, `seasonal_xp_progress`, `lifetime_level`, `lifetime_xp_progress`, `capacity_42d`, `freshness`, `neglect_state`, `cold_start`, `injury_flagged`, `active_threshold_met`).
     * **Canonical Sub-Region Overlay** *(shared overlay accessible from BOTH **View 1 Today Hub** and **View 26 Character Sheet**)*: `muscle_id`, `caller_view` (`TODAY_HUB | CHARACTER_SHEET`), Sub-region Target vs. Actual shares (`7d` | `42d` | `Season`), L1 error, recent Sub-Region Balance Bonus status.
     * **Bodyweight Log:** `Bodyweight_eff`, chronological `BodyweightRecord[]` (`id`, `local_date`, `raw_value`, `unit`).
     * **Achievements:** Earned & in-progress One-Off and Recurring Achievements (`id`, `name`, `description_localized` [e.g., `100k lb` ↔ `45k kg`, `500 mi` ↔ `800 km`], `completion_count`, `current_si_progress`, `next_si_target`, `xp_reward`).
     * **XP Loot History (Ledger):** Reverse-chronological paginated `LedgerEntry[]` (`id`, `local_date`, `source_type: COMMIT|AMEND_DELTA|BODYWEIGHT_CHECKIN|WEEKLY_CLOSE|ACHIEVEMENT`, `bucket: A|B`, `xp_delta`, `muscle_id` [nullable], `commit_id` [nullable], `description`).
     * **Past Quarterly Rewinds:** List of closed Seasons with archived snapshots (`season_id`, `final_seasonal_athlete_level`, `commit_count`).
   * **Write:**
     * Edit or Delete a `BodyweightRecord` (recomputes derived `Bodyweight_eff`; deleting a same-day check-in reverses that day's `+20 XP` check-in delta Ledger Entry to maintain strict XP sync).
3. **Interactive Elements**
   * **9-Muscle Skill Grid Item:** Tap → opens **Canonical Sub-Region Overlay** anchored to that muscle (`caller_view = CHARACTER_SHEET`; offers `7d`/`42d`/`Season` window switcher, `Open Muscle Deep-Dive` → **View 19**, and `Close` returning cleanly to the caller view — **View 26** when opened here, or **View 1** when opened from Today Hub).
   * **Bodyweight Controls:** `+ Log Bodyweight` → **View 4**; tap/overflow on record → Edit (**View 4**) or Delete (with confirmation).
   * **Achievements Filter:** `All` | `Earned` | `Recurring` | `In Progress`.
   * **XP Ledger Filter & Row Tap:** Filter by `All | Bucket A | Bucket B | Source Type`; tapping a Commit/Amend ledger entry navigates to **View 22 (Commit Detail)** (if commit was hard-deleted, displays deleted audit label without navigating).
   * **Past Quarterly Rewinds List Item:** Tap → opens **View 27 (Quarterly Rewind View)** for that `season_id`.
4. **UI States**
   * **Loading:** Hydrates hero stats and 9-muscle skill grid immediately; paginates XP Ledger and Bodyweight Log asynchronously.
   * **Empty:** First launch shows Lv. 1 across all 4 tracks, `0` Streak, empty Bodyweight Log, empty Ledger, zero Past Rewinds (`"Your first Quarterly Rewind unlocks at the end of Q[X]"`), and `0%` Achievement progress.
   * **Error:** Inline retry on ledger/log query error.
   * **Success:** Strictly synchronized Seasonal & Lifetime Levels matching Ledger sum (reflecting any downward adjustments from Amends/Hard Deletes).
5. **Sync / Latency Behavior**
   * Weekly Close (`WEEKLY_CLOSE` ledger awards), Streak decay, and Quarterly Seasonal resets are materialized during the **Lazy Catch-Up Pass on app open** (§0.2). Hero/Skill Grid read once on focus from local DB/cache; Ledger & Bodyweight Log cursor-paginated (`50` rows/page). Updates reactively on Bodyweight Entry, Commit, Amend, Hard Delete, or Unit Toggle. Fully offline.

---

### View 27: Quarterly Rewind View
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 8, CUJ 6, Edge Case 4 (Immutable Archive).
   * **Entry Points:** Quarterly Rollover banner on **View 1 (Today Hub)** (triggered by the **Lazy Catch-Up Pass on app open** when a calendar quarter boundary is crossed), `Past Quarterly Rewinds` link beside Exercise Contribution Graph (**View 1 / 18**), or Rewinds archive in **View 26 (Character Sheet)**.
2. **Data Requirements (Read/Write)**
   * **Read (Immutable Archived Snapshot for `season_id`):**
     * `season_id` (`YYYY-Q[1-4]`), `date_range`.
     * Final pre-reset `seasonal_athlete_level` & `total_seasonal_xp`, plus final `seasonal_level` per each of the 9 Major Muscle Groups.
     * Aggregate totals: `total_commits`, `total_working_sets`, `total_effective_tonnage_si` (displayed localized in `lb`/`kg`), `total_cardio_distance_si` (localized in `mi`/`km`), `longest_effective_streak`, `completed_branch_cycles_count`.
     * Highlights: Top PRs (`exercise_name`, `anchor`, `reactive`, `local_date`), Capacity Highs achieved, Nonagon & Sub-Region Balance final snapshot, Achievements unlocked during the Season.
   * **Write:** Marks `rewind.viewed = true` (clears Today Hub rollover banner). Snapshot data itself is strictly **read-only / immutable** (never mutated by retroactive amends in closed seasons).
3. **Interactive Elements**
   * **Season Selector** *(if multiple archived Rewinds exist)*: Switch between archived quarters.
   * **Close / Return:** Returns to caller (**View 1**, **View 18**, or **View 26**).
4. **UI States**
   * **Loading:** Reads frozen `QuarterlyRewindSnapshot` record from local DB.
   * **Empty:** If user opens Rewinds Archive before completing their first full quarter (or after a 2-year FitNotes import, which intentionally does NOT generate retroactive past Rewinds per Edge Case 6), displays `"No archived Quarterly Rewinds yet"`.
   * **Error:** Inline message if snapshot record missing/corrupted.
   * **Success:** Complete immutable summary of the closed quarter in user's current unit system.
5. **Sync / Latency Behavior**
   * Single local read of frozen snapshot; unit conversion applied at view time. Fully offline.

---

## Group F: Exercise Library Spoke

### View 28: Exercise Library (Catalog, Bulk Visibility, Consolidation & Merge)
1. **Purpose & Entry Points**
   * **CUJs Served:** Section 2.3 (Curated Catalog, Bulk Enable/Disable, Soft Canonical Name Consolidation, Merge Exercises, Edge Case 3).
   * **Entry Points:** Spoke navigation from **View 1 (Today Hub)**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Full Exercise catalog (`~200–250` curated + custom): `id`, `canonical_name`, `synonyms[]`, `family_id`, `family_name`, `primary_muscle_ids[]`, `movement_verb`, `equipment_type`, `is_hidden`, `active_version_number`, `total_commits_count`, `referenced_by_template_ids[]`.
     * Detected **Soft Canonical Name Consolidation** suggestions (e.g., custom exercise similar to curated canonical name or family naming mismatch).
     * Saved `StationPreset[]` count (link to manage presets).
   * **Write:**
     * **Bulk Enable / Disable:** Batch updates `exercise.is_hidden` (removes from Quick Search only; never breaks Templates or history; non-version-triggering).
     * **Soft Canonical Name Consolidation Actions:** `Ignore` (dismisses suggestion), `Rename Mine` (updates `canonical_name`; non-version-triggering), or `Batch-Rename Family` (updates display names across family).
     * **Merge Exercises:** Migrates all historical `CommitSet` / `DraftSet` / `WorkoutTemplate` references from `source_exercise_id` into `target_exercise_id`, reconciles/creates compatible `ExerciseVersion` lineage, recomputes derived calibration/PRs/analytics forward, and archives/removes `source_exercise_id`.
     * **Delete Exercise (Edge Case 3):**
       * Strictly **forbidden** when `total_commits_count >= 1` (UI offers `Hide` or `Merge` instead).
       * When `total_commits_count == 0 && referenced_by_template_ids.length > 0`, prompts modal requiring user to remove or replace the exercise in affected Templates before deletion.
       * When `total_commits_count == 0 && referenced_by_template_ids.length == 0`, deletes immediately with confirmation.
3. **Interactive Elements**
   * **Two-Path Discovery Filters & Search:** Path 1 (Muscle, Movement Verb, Equipment, Family filters) and Path 2 (Name/Synonym typeahead search), plus `Show Hidden` toggle.
   * **Bulk Visibility Mode Toggle:** Enables multi-select checkboxes + `Enable Selected` / `Hide Selected` batch bar.
   * **Consolidation Suggestion Banner/Drawer:** `Ignore`, `Rename Mine`, `Batch-Rename Family`.
   * **Exercise Row:** Tap → **View 29 (Exercise Editor)**; overflow (`⋮`) → `Hide / Unhide`, `Merge into Another Exercise` (opens Merge Confirmation Modal), `Delete` (enforces Edge Case 3 guardrails).
   * **Merge Confirmation Modal:** Select Target Canonical Exercise, inspect migration preview (`X` historical sets, `Y` templates affected, Reactive metric compatibility check, Anchor unit-class calibration warning), `Confirm Merge` (disabled when Reactive metrics are incompatible).
   * **`+ Add New Exercise`:** Opens **View 29**.
   * **`Manage Station Presets`:** Opens **View 9** in library management mode.
4. **UI States**
   * **Loading:** Local catalog hydration; progress spinner during atomic `Merge Exercises` + analytics recomputation.
   * **Empty:** Filtered search empty state with `Clear Filters` and `+ Add New Exercise`.
   * **Error:**
     * Attempt to delete exercise with `>= 1` commit → blocked with explicit guardrail message offering `Hide` or `Merge`.
     * Attempt to merge exercises with incompatible Reactive metrics (e.g., `Reps` vs. `Duration`) → **hard-blocked** (Confirm Merge disabled with explicit error message). Differing Anchor unit classes with compatible Reactive metrics remain allowed with an explicit calibration-reset warning.
   * **Success:** Organized catalog with instant bulk toggles and safe migration workflows.
5. **Sync / Latency Behavior**
   * Bulk Enable/Disable applies optimistically and persists in a single local transaction. `Merge Exercises` runs atomically on a local background worker followed by derived-analytics refresh and queued Google Drive backup. Fully offline.

---

### View 29: Exercise Editor & Gemini AI Creator (with Version History)
1. **Purpose & Entry Points**
   * **CUJs Served:** Section 2.3 (Gemini AI Assist, Exercise Versioning, Modular Measurement Profiles).
   * **Entry Points:** `+ Add New Exercise` from **View 10 (Exercise Selector)**, **View 24 (FitNotes Wizard)**, or **View 28 (Exercise Library)**; `Edit Exercise` from **View 8 (Exercise Bottom Scrim)** or **View 28**.
2. **Data Requirements (Read/Write)**
   * **Read:**
     * Existing `Exercise` + active `ExerciseVersion` (when editing) or blank form (optionally pre-seeded with search query/filters):
       * **Non-version-triggering fields:** `canonical_name`, `setup_notes`, `rest_seconds_override`, `default_station_preset_id`, `is_hidden`.
       * **Version-triggering fields:** `family_id`, `major_subregion_ratios` (Primary `1.0` + optional Secondary `0.25–0.50` + sub-region split), `systemic_cost_factor` (numeric, e.g., `0.55–2.0`), `measurement_profile` (`anchor_dimension`, `reactive_dimension`, `pinned_tracked_dimensions[]` chosen from `Load`, `Reps/Throws`, `Duration/TUT`, `Distance`, `Incline`, `Speed`, `Level`, `Tempo`).
     * `total_commits_count` (determines in-place mutation vs. new immutable `ExerciseVersion` creation).
     * `is_mid_workout_edit` boolean (when opened from View 8).
     * Read-only `ExerciseVersion[]` history list (`v1`, `v2`, …, created timestamp, commit count per version, field snapshot).
     * Gemini AI Assist response payload: matched local catalog duplicates (enabled or hidden) + web-grounded pre-fill suggestions (Name, Family, Major/Sub-Region ratios, relative Systemic Cost Factor benchmarked against catalog, Measurement Profile).
   * **Write:**
     * **Save New Exercise:** Creates `Exercise` + `ExerciseVersion (v1)` (enabled by default).
     * **Save Edited Exercise:**
       * If `total_commits_count == 0`: mutates `Exercise` & `v1` in place.
       * If `total_commits_count >= 1` AND only non-version-triggering fields changed: mutates `Exercise` in place (NO new version).
       * If `total_commits_count >= 1` AND any version-triggering field changed: creates immutable `ExerciseVersion (vN+1)`. Calibration (`s_{e,m}`, `k_e`) carries over for ratio/Systemic-Cost bumps, OR resets to Tier 2 / Tier 0 cold calibration if Measurement Profile Anchor unit class or Family changed incompatibly. If `is_mid_workout_edit == true`, applies new version to **future/unlogged sets only** without mutating already-logged sets.
3. **Interactive Elements**
   * **Gemini AI Assist Section:**
     * Freeform description input (auto-injects any already-filled form fields + local reference catalog benchmarks).
     * **`Auto-Fill with Gemini`** button: Queries local catalog (enabled + hidden) AND web-grounded Gemini; if a local catalog match exists (including hidden), offers 1-tap `Use / Unhide Existing Exercise` instead of creating a duplicate; otherwise pre-fills all form fields for user review before Save.
   * **Form Controls:** Name, Setup Notes, Rest Override, Default Station (**View 9**), Hide toggle, Family selector (with create new Family), Major Muscle & Sub-Region credit sliders/inputs, Systemic Cost Factor input (with archetype benchmark reference), Modular Measurement Profile builder (pick 1 Anchor, 1 Reactive, `0..N` Pinned/Tracked metrics).
   * **Version Impact Banner *(conditional)*:** Automatically displayed whenever editing a version-triggering field on an exercise with `>= 1` commit, stating: (a) `"Creates Exercise Version v[N+1]"` (for future/unlogged sets only if mid-workout) and (b) whether calibration carries over or resets.
   * **Version History Expander:** Displays read-only diffs across `v1..vN`.
   * **`Save Exercise`** / **`Cancel`**.
4. **UI States**
   * **Loading:** Inline loading indicator on `Auto-Fill with Gemini` (cancellable; manual form remains editable).
   * **Empty (New Exercise):** Blank fields with sensible defaults (`Load × Reps`, `Total` load mode) and Gemini AI Assist input ready.
   * **Error:**
     * Offline / Gemini key missing / API failure → inline non-blocking error banner on Gemini Assist section; manual form remains 100% functional (and local catalog duplicate check still runs offline).
     * Validation errors: missing Name, zero Primary Muscle groups, sub-region shares not summing to `100%` within a credited muscle, duplicate Anchor/Reactive dimension, or `systemic_cost_factor <= 0`.
   * **Success:** Pre-filled reviewable fields from Gemini or cleanly persisted Exercise/Version.
5. **Sync / Latency Behavior**
   * Gemini Assist is an optional async unary network request (`20s` timeout) paired with instant local catalog duplicate lookup.
   * Form validation and Save are synchronous/atomic local DB writes; enqueues Google Drive backup.

---

## Group G: Settings & Data Portability Spoke

### View 30: Settings Screen (including Backup, Restore & Gemini Auth Modals)
1. **Purpose & Entry Points**
   * **CUJs Served:** CUJ 8, Section 5.2 (Data Portability & Backup), INTERACTION_SPEC Section 5.
   * **Entry Points:** Settings (`⚙️`) icon from **View 1 (Today Hub)** or deep links from Gemini error banners (**View 16, 17, 29**).
2. **Data Requirements (Read/Write)**
   * **Read & Write (`UserPreferences`):**
     * **Root-Level:** `unit_system` (`IMPERIAL` [`lb`/`mi`] | `METRIC` [`kg`/`km`]). Changing converts displayed metrics and localized achievement labels (`100k lb` ↔ `45k kg`; `500 mi` ↔ `800 km`) without mutating stored raw set values or double-awarding SI-evaluated achievements.
     * **Schedule:** `week_start_day` (`MONDAY`..`SUNDAY`, default `MONDAY`). Anchors Weekly Close, First Commit of the Week, and Non-Zero All-Muscles Bonus.
     * **Timers & Alerts:** `default_rest_seconds`, `vibrate_enabled` (boolean), `vibrate_pattern` (enum), `vibrate_intensity` (scalar/enum), `chime_sound` (enum/asset), `chime_volume` (`0–100%`, Media audio channel).
     * **Athlete Profile (Optional):** `age` (nullable integer), `sex` (nullable enum). Used strictly for optional Population Reference Floors during Cold Start and informational balance cues.
     * **Display Preference:** `stick_figure_mode` (boolean).
   * **Read & Write (Gemini AI Auth):**
     * `auth_mode` (`API_KEY` | `GOOGLE_SIGN_IN` | `NONE`), `api_key_configured` (boolean — actual key stored encrypted in Android Keystore, never rendered in plaintext after save), `google_account_email` (nullable).
   * **Read & Write (Backup, Restore & Export):**
     * `gdrive_auto_backup_enabled` (boolean), `gdrive_account_email` (nullable), `last_backup_at_utc` (nullable), `last_synced_remote_revision_id` (nullable), `backup_queue_status` (`IDLE | QUEUED | UPLOADING | CONFLICT_PAUSED | FAILED`), `last_backup_error` (nullable).
     * Available Google Drive snapshot metadata (`snapshot_timestamp_utc`, `commit_count`, `schema_version`) when initiating Restore.
3. **Interactive Elements**
   * **Root-Level Unit System Toggle (`Imperial (lb / mi)` ↔ `Metric (kg / km)`):** Immediate local update across all views.
   * **Week-Start Day Picker:** Dropdown/modal selector.
   * **Global Default Rest Timer Picker** + **Audio & Haptic Controls** (Vibrate toggle, Pattern, Intensity, Chime Sound, Chime Volume slider, **`Test Alert`** button).
   * **Optional Age & Sex Inputs** + `Clear` button (with explanatory note on Cold-Start floors).
   * **Stick Figure Mode Toggle.**
   * **Gemini AI Auth Modal:** Enter/Update API Key (with `Test Connection` validation), OR `Sign in with Google`, `Remove Credentials`, and privacy disclosure (`"Only anonymized structured summaries are sent"`).
   * **Google Drive Auto-Backup Controls:** Connect/Disconnect Google Account, Auto-Backup toggle, **`Backup Now`** button, plus conflict-resolution actions (`Overwrite Drive` | `Restore from Drive`) when `backup_queue_status == CONFLICT_PAUSED`.
   * **`Restore Full Snapshot` Action (from Google Drive or Local JSON):** Opens destructive **Overwrite Confirmation Modal** displaying target snapshot timestamp/commit count and explicit warning that **all current local data will be overwritten** (Safe Merge is deferred to v1.1) → requires explicit confirm → replaces local DB, stops any active Draft/Timer, rebuilds derived caches, and restarts at **View 1**.
   * **Local Open Export Actions:** `Export Full Snapshot (JSON)` and `Export Flat Data (CSV — Workouts & Bodyweight)` (opens system file save/share picker).
   * **`Import FitNotes Backup (.fitnotes / CSV)` Shortcut:** Opens **View 24 (FitNotes Import Wizard)**.
4. **UI States**
   * **Loading:** Progress state for `Test Connection` (Gemini), `Backup Now`, `Export JSON/CSV`, and blocking progress state during atomic `Restore Full Snapshot`.
   * **Empty:** Unconfigured Gemini shows `"Not configured — Local Planner remains active"`; unconnected Google Drive shows `"Local offline only"`.
   * **Error:**
     * Invalid Gemini key / network failure → inline validation error; does not corrupt existing config.
     * Incompatible schema version or corrupted JSON on Restore → aborts safely before modifying local DB and reports exact error.
     * Google Drive upload failure → displays non-blocking failed state with `Retry` (commits remain safe locally).
   * **Success:** Immediate preference persistence; backup timestamp and export file confirmation displayed clearly.
5. **Sync / Latency Behavior**
   * All local preferences persist synchronously/immediately and notify active subscribers.
   * Google Drive backup/list/restore and Gemini key validation are explicit async network operations that degrade gracefully when offline.
   * Local JSON/CSV export and Restore execute on background local I/O workers.

---

## Approved Architectural Decisions (Normative)

All backend, state-management, and contract decisions below are **approved and finalized** for the Technical Planning Agent (no open questions remain):

1. **Commit Feed, XP Ledger & Multi-Day History Pagination**
   * Use keyset/cursor pagination ordered by `(local_date DESC, created_at DESC)` in pages of `30` Commits (**View 21**) and `50` Ledger/Bodyweight rows (**View 26**). Calendar and Contribution Graph views query pre-aggregated daily projection rows rather than raw set tables.

2. **Derived Analytics Recomputation Strategy (Materialized Cache)**
   * Persist a versioned derived-metrics cache (daily EWMA snapshots + current calibration state) that incrementally recomputes forward from the earliest mutated `local_date` on Commit, Amend, Delete, Recovery Window change, Merge, or Import. Compute view-time normalized chart series asynchronously in a local worker when opening Data Lab views.

3. **Inline Metric Editing & Live Adjustment Layer Debounce**
   * Trigger Live Adjustment suggestion chips strictly on working-set completion and on inline metric editor save/dismiss (never mid-keystroke). Inside **View 8 (Exercise Bottom Scrim)**, debounce live `% Overload` ghost previews by `250ms`.

4. **FitNotes 2-Year Batch Replay Execution & Cancellation Semantics (`.fitnotes` SQLite & CSV)**
   * Run the dual-format replay (native `.fitnotes` SQLite backup or CSV exports) inside a single atomic local DB transaction on a background worker, streaming discrete stage/count progress (`Parsing` → `Deduplicating` → `Replaying X / N Commits` → `Rebuilding Cache`) to **View 24** (finalizing each imported segment immediately with `finalization_status = FINALIZED` and `lootbox_opened = true`). Cancelling or crashing mid-import rolls back the transaction cleanly so zero partial state persists.

5. **Google Drive Auto-Backup Coalescing, Retry & Foreign-Snapshot Conflict Policy**
   * Coalesce rapid mutations into a single pending background upload job with exponential backoff upon connectivity restoration. Track `last_synced_remote_revision_id`; if a remote snapshot has a different newer revision before upload, pause auto-overwrite (`CONFLICT_PAUSED`) and surface a non-blocking warning in **View 30 (Settings)** letting the user choose `Overwrite Drive` or `Restore from Drive`.

6. **Overlapping Recovery Window Precedence**
   * Apply strict per-muscle precedence: `Layoff Re-Entry` > `Vacation` (freezes whole-body EWMAs & streaks) > `Injury` (excludes flagged muscle/exercise from baselines, Neglect, Overload, Well-Rounded, and Template completion) > `Deload` (scales remaining uninjured muscles `-40%` sets / `-10%` Anchor and lowers completion threshold to `>= 50%`).

7. **Stale Draft `> 18h` Inactivity Definition & Evaluation Trigger**
   * Persist `last_activity_at_utc` updated on any Draft interaction (set complete/un-complete, metric/attribute edit, add/delete/reorder set, timer adjustment). Evaluate the `18h` cutoff lazily on app foreground / **View 1** mount / **View 5** resume; if exceeded, transition to `Stale`, halt any running Elapsed Timer at `last_activity_at_utc`, and present **View 2**.

8. **Custom Chart Builder Series Limits & Multi-Granularity Alignment**
   * Cap each Custom Chart at `2` series (1 per Y-axis in Dual-Axis mode) and `5` pinned charts on Today Hub. Align all series by `local_date` buckets (sum for `Volume`/`XP`; mean for `Sentiment`/`Density`; max for `Est. 1RM`/`Raw Weight/Reps`; daily value for `Capacity`/`MSI`/`Bodyweight_eff`).

9. **Auto-Mined Insights Candidate Rules & Refresh Cadence**
   * Evaluate a fixed deterministic suite of bucket comparisons (e.g., High vs. Low Sentiment performance, High vs. Low Freshness overload rate, High vs. Normal Session Density PR rate, Short vs. Long Rest drop-off) asynchronously after each Commit/Amend/Import, caching results and surfacing only insights where **both** compared buckets satisfy `N >= 10`.

10. **User-Edited Sub-Region Target Shares & Historical XP Integrity**
    * Validate that edited shares per Major Muscle Group sum strictly to `100%` (with 1-tap `Reset to Defaults`). Updated shares immediately recompute displayed Target-vs-Actual views (`7d`/`42d`/`Season`) and govern future commits' Sub-Region Balance Bonus, while NEVER retroactively modifying frozen historical XP Ledger entries.

11. **Stale Draft Option 1 (`Commit Logged & Copy Remaining Plan`) Template Attribution**
    * Create the carried-over remainder as a standalone Draft (`workout_template_id = null`, storing `copied_from_template_name` for display only) so a partial tail session does not inadvertently fail a Branch Template completion check.

12. **Copy Commit Template Attribution**
    * Per Section 2.1 (*"For Blank Slate, Copy, or AI-generated sessions, fall back to the user's global 42-day per-session mean"*), `Copy Commit` always creates a standalone Draft (`workout_template_id = null`) and does not trigger `"Update Workout Template"` or Branch Cycle progression.

13. **Gemini AI Transport Pattern (Unary Structured JSON)**
    * Use unary structured-JSON requests with a `20s` client timeout and explicit user `Cancel` / `Retry` controls so every response is strictly validated against local catalog IDs, measurement profiles, and `2–7` template bounds before rendering.

14. **Foreground Service Notification Controls**
    * Expose read-only countdown + `+30s` and `Skip` actions on the persistent Foreground Service notification, bound to the exact same Timer State Controller as **View 6 (Active Session Footer Drawer)** so state never diverges.

15. **Single-Pass Debrief Finalization & Pending Lootbox Semantics**
    * Finishing a live workout persists raw data immediately as `finalization_status = PENDING_DEBRIEF` (zero XP written yet); each optional Debrief input persists as entered; and all derived engine outputs (Stimulus, Loads, PRs, Template Completion/Cycle, Calibration, XP & Ledger, Levels, Update Template) compute and freeze **once** atomically on intentional Debrief close (immediately showing Loot Chest), on next app open's Lazy Catch-Up Pass after crash (ordered strictly before daily/weekly/quarterly rollovers, leaving `lootbox_opened = false` so Today Hub surfaces `Pending Lootbox`), or before starting a new workout. `lootbox_opened` tracks only whether the reveal animation was viewed. Retro-logged commits (**View 23**) and imported commits (**View 24**) finalize immediately on Save / inside batch replay. Post-finalization edits go strictly via `commit --amend`.
