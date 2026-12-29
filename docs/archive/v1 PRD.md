> [!WARNING]
> **HISTORICAL / ARCHIVED v1 SPEC — DO NOT USE AS CURRENT SOURCE OF TRUTH.**
> Superseded by live code and active docs: [CODEBASE_MAP.md](../CODEBASE_MAP.md) · [DECISIONS.md](../DECISIONS.md) · [UI_CONTRACTS.md](../UI_CONTRACTS.md) · [DESIGN_TOKENS.md](../../design-prototype/DESIGN_TOKENS.md).

# Git Good — Product Requirements Document (`v1 PRD.md`)

> **Status:** v1.0 (MVP — Final)  
> **Platform:** Android (Local Offline-First; Optional Gemini AI & Unified Versioned Full-Data File Export/Import)  
> **Companion Specifications:**
> * Structural UI, data & state contracts: [v1 STRUCTURAL_UI_SPEC.md](./v1%20STRUCTURAL_UI_SPEC.md)
> * Tunable constants & XP rates: [v1 XP_ECONOMY.md](./v1%20XP_ECONOMY.md)
> * Visual styling, layouts & animations: [v1 VISUAL_DESIGN.md](./v1%20VISUAL_DESIGN.md)
> * Mobile gestures, timings & Bottom Scrim UX: [v1 INTERACTION_SPEC.md](./v1%20INTERACTION_SPEC.md)
> * Deferred post-MVP features (COROS / Health Connect / Renpho / Safe Merge): [v1.1 PRD.md](./v1.1%20PRD.md)

---

## 1. Scope, Vision & Domain Glossary

### 1.1 Product Goal
Git Good is a single-user Android fitness tracker combining fast, low-friction gym logging with personal data analytics and RPG progression. The application MUST operate 100% offline for all core logging, timer, Capacity, prediction, calibration, and XP workflows; optional online features (Gemini AI) MUST degrade gracefully without blocking use.

### 1.2 Explicit Non-Goals (v1.0)
* External wearable, smart-scale, or health-platform auto-sync (COROS Pace 4, Android Health Connect, Renpho, Strava), automatic Google Drive cloud sync, and Safe Merge — deferred to [v1.1 PRD.md](./v1.1%20PRD.md).
* Body tape measurements (waist, arms, etc.; if present in FitNotes `.fitnotes` backups or Body Tracker CSVs, MUST be ignored on import).
* Social features, leaderboards, anti-cheat verification, exercise tutorials, paid coaching, iOS/Web parity, and nutrition/macro tracking.
* Bodyweight goal lines, saved superset-group rest timers, multi-gym profiles, and automated multi-week mesocycle periodization.

### 1.3 Domain Glossary & Canonical Entities
All downstream specifications MUST use these canonical entity names and metaphors consistently:

| Term | Definition |
| :--- | :--- |
| **Exercise** | A canonical movement definition with an immutable `uuid`, display name, active `Exercise Version`, enabled/hidden flag, and optional Setup Notes. |
| **Exercise Version** | An immutable snapshot (`v1`, `v2`, …) of an Exercise's version-triggering fields: Major/Sub-Region ratios, Measurement Profile, Family, and Systemic Cost Factor. |
| **Family** | An analytical grouping of movement variants sharing a movement pattern and Reactive metric (e.g., *Bicep Curl*, *Horizontal Row*). |
| **Station Preset** | A reusable equipment configuration storing Pulley Ratio, Load Mode (`Total` / `Per-Hand` / `Unilateral`), Base Weight, Increment Step, and Input Unit. |
| **Set** | An atomic, timestamped execution record belonging to a Draft or Commit, storing raw inputs, Station snapshot, Exercise Version ID, attributes, and completion state. |
| **Draft** | An uncommitted workout state holding planned/staged and completed Sets. |
| **Commit** | A finalized workout container (metaphor for a logged workout) keyed to a `(local_date, timezone)` session, holding one or more ordered **Commit Segments** (with durable **Commit Sections**, **Commit Exercises**, and **Commit Sets** persisted on finish), whose derived engine outputs (Set Stimulus, Session Loads, Template Completion, PR events, Calibration Snapshot, and XP Ledger awards) freeze atomically **at Finalization** (when Debrief closes intentionally or via Lazy Catch-Up after crash, on Retro Save, or during Batch Import). Starting another workout on the same `local_date` in the same timezone appends a new Segment to that day's Commit. Editing a finalized Commit is an **Amend** (`commit --amend`). |
| **Workout Template** | A reusable single-session workout plan defining an ordered list of Exercises or Muscle Slots, custom section titles, set counts, Reactive goal ranges, rest overrides, and superset links. |
| **Branch** | A named, ordered collection of `2–7` **Workout Templates** representing a focused training block or split (just as a `git branch` develops a feature—e.g., *"Focus on Arms"*, *"Maintenance"*), tracked across repeatable Cycles. |
| **Cycle** | One active traversal of a Branch, tracking each Workout Template's state (`pending`, `complete`, `skipped`) and a `sequence_intact` flag. |
| **Season** | A calendar quarter (`Q1`: Jan–Mar, `Q2`: Apr–Jun, `Q3`: Jul–Sep, `Q4`: Oct–Dec) governing Seasonal Levels and Quarterly Rewinds. |
| **Ledger Entry** | An append-only XP transaction row tied to a Commit, Amend, Bodyweight Check-In, Weekly Close, or Achievement. |
| **Recovery Window** | A dated interval tagged `Deload`, `Injury` (per muscle/exercise), or `Vacation` governing baselines, targets, and streaks. |
| **Bodyweight Record** | A timestamped bodyweight reading (stored with UTC timestamp, original offset, canonical `local_date`, and raw unit). |
| **Diff** | The delta between a Commit's performance/Capacity and the user's recent baseline. |

---

## 2. Unified Capacity Model & Domain Math

### 2.1 Capacity Terminology, Formulas & Rules
To avoid overloading the word "capacity," the system MUST distinguish six metrics (all numeric defaults live in [v1 XP_ECONOMY.md](./v1%20XP_ECONOMY.md)):

1. **Set Stimulus ($S_{\text{set}}$):** A bounded, monotonic scalar measuring physiological work for one completed working Set across both heavy low-rep and light high-rep efforts.
   * Let $\rho = \min(A / A_{1,e}, 1.0)$ be relative Anchor intensity on the exercise's decay curve, $R_{\text{eff}} = \min(R, 30)$ be bounded completed Reactive units (manual entry allows any non-negative integer $R$, including $R > 30$, clamped to `30` for Stimulus), and $\text{RIR}$ be effective Reps in Reserve (explicit per-exercise feedback if present; otherwise fallback `2.0 RIR`).
   * Stimulus MUST satisfy: (a) strictly defined and finite at $R = 1$ and $\rho = 1.0$, (b) strictly increasing with $R_{\text{eff}}$ and $\rho$, (c) decreasing with excess RIR, and (d) normalized so a standard working set ($R = 8, \rho = 0.80, \text{RIR} = 2.0$) equals **`1.0` Stimulus Unit** ($S_{\text{ref}} \approx 1.98$):
     $$S_{\text{raw}} = \frac{R_{\text{eff}}}{1 + 0.15 R_{\text{eff}}} \cdot \left(0.35 + 0.65\,\rho^{1.5}\right) \cdot \frac{1}{1 + 0.25\,\text{RIR}}, \qquad S_{\text{set}} = \frac{S_{\text{raw}}}{S_{\text{ref}}}$$
   * For non-weight profiles (isometrics, tempo, conditioning), $\rho$ is derived identically from the profile's Anchor $A / A_{1,e}$ and $R$ is normalized Reactive units (e.g., duration blocks or cycles).
   * `Warmup` sets produce `S_set = 0`.
2. **Session Muscle Load ($L_{m,\text{sess}}$):** Sum of $S_{\text{set}} \cdot w_{e,m}$ across all completed working sets in a session for Major Muscle Group $m$, where Primary credit $w_{e,m} = 1.0$ and Secondary credit $w_{e,m} \in [0.25, 0.50]$. Credit weights are **not** normalized across muscles (so compound lifts naturally credit both primary and synergist tissues); Systemic Cost is NEVER multiplied into $L_{m,\text{sess}}$ so compounds are not double-counted.
3. **Muscle Capacity ($C_m$, 42d) & Acute Muscle Load ($A_m$, 7d):**
   * Both are **daily EWMAs** updated each local calendar day from daily total $L_m$: $\tau_{\text{cap}} = 42\text{d}$ for $C_m$, $\tau_{\text{acute}} = 7\text{d}$ for $A_m$. Both display as **weekly-equivalent rates** (`daily_EWMA × 7`).
   * **Freshness:** $C_m - A_m$. Drives Synergist Pre-Fatigue warnings, the Neglect & Fatigue Map, and Tier 1 inter-session readiness adjustments.
   * **Neglect:** Defined by the Acute:Chronic ratio $A_m / C_m$ falling below configured warning/neglect thresholds (only evaluated once $C_m$ exits Cold Start).
   * **Active (Non-Zero) Muscle Threshold:** Because an EWMA never literally reaches `0`, a muscle counts as active when $C_m \ge \text{active\_threshold}$ (`0.15` weekly-equivalent units in `XP_ECONOMY.md`).
4. **Session Muscle Baseline ($B_{t,m}$) & `% of Expected`:**
   * To prevent light/heavy splits from distorting expectations, session baselines are keyed per **`(Workout Template, muscle)`** as an EWMA of prior qualifying commits for that Template where muscle $m$ received credit `≥ 0.5` (excluding Deload/Injury commits). For Blank Slate, Copy, or AI-generated sessions, fall back to the user's global 42-day per-session mean for muscle $m$.
   * **% of Expected:** $L_{m,\text{sess}} / B_{t,m}$.
   * **Capacity High:** Triggered when $L_{m,\text{sess}}$ sets a new maximum over a rolling `90-day` lookback for muscle $m$ by at least a `+5%` margin. Capped at **1 burst per muscle per Commit**.
5. **Session Systemic Load ($L_{\text{sys,sess}}$) & Systemic Capacity ($C_{\text{sys}}$, 42d):**
   * $L_{\text{sys,sess}} = \sum_{\text{sets}} S_{\text{set}} \cdot \text{SystemicCost}_e$, where `SystemicCost_e` is a per-exercise attribute (**Gemini AI-assisted relative to existing exercises in the catalog**, user-editable, version-triggering; e.g., squats `~1.9`, curls `~0.55`). `SystemicCost_e` is used **exclusively** for Systemic Load and the Session Workout Capacity XP curve—never for Muscle Load.
   * **Expected Systemic Baseline ($B_{\text{sys},t}$):** Keyed per **Workout Template** (so an Arms Template is not penalized as a micro-session and a Leg Template is not penalized as overtraining), falling back to global 42-day $C_{\text{sys}}$ for non-Template sessions.
   * **Single-Pass Capacity XP Scaling ($M_{\text{cap}}$):** Applied **once** across Stimulus-weighted workout Effort XP (never double-scaling individual sets and bonuses) with a gentle micro-session floor (`0.75` for $r < 0.50$, ramping linearly to `1.00` at $r = 0.80$), peak `1.00` across $0.80 \le r \le 1.50$, and a **marginal-only** overtraining taper on excess work above $r > 1.50$ so total session XP remains strictly monotonic (exact constants in `XP_ECONOMY.md`).
6. **Cold Start, Population Floors & Recovery Modes:**
   * **Per-Muscle Cold Start:** Active for muscle $m$ while qualifying sessions crediting $m$ (`credit ≥ 0.5`) are `< 6`. Automatically skipped if imported history supplies `≥ 6` sessions. During Cold Start, Capacity High XP is linearly dampened and neglect alerts are suppressed.
   * **Age/Sex Population Reference Floors:** Optional Age and Sex (with Bodyweight) unlock minimum healthy Muscle Capacity floors (in weekly-equivalent Muscle Capacity units; fallback neutral prior when Age/Sex is omitted). Used **only** as Cold-Start priors and informational balance cues—including structural pattern ratios mapped onto the 9 groups and sub-regions (**Push** = `Chest + Front/Side Delts + Triceps` vs. **Pull** = `Back + Rear Delts + Biceps + Forearms`; **Posterior** = `Hamstrings + Glutes + Lower Back` vs. **Quads**). Imbalance is treated as normal; maintaining all 9 groups above the active threshold earns a weekly bonus.
   * **Recovery Mode Matrix:**

   | Mode | Updates Baselines ($B_{t,m}$, $C_m$)? | 42d Capacity & Streak Behavior | Template Completion Threshold | Scope |
   | :--- | :--- | :--- | :--- | :--- |
   | **Deload** | No (`B_{t,m}` and `C_m` held flat; EWMA paused for `C_m` while `A_m` decays normally so Freshness rises) | Targets auto-scaled (`−40%` sets, `−10%` Anchor); streak stays alive | Lowered to **`≥ 50%`** expected load | Whole body; default `7d` auto-expire |
   | **Injury / Tweak** | Excluded for flagged muscle(s) only | Flagged muscle(s) excluded from Neglect, Overload prompts & Well-Rounded checks; suggests swaps | Flagged muscle(s) excluded from Template completion check | Per muscle or per exercise; persists until user clears (or optional `14d` check-in prompt) |
   | **Vacation** | No commits expected | Freezes both `C_m`/`A_m` decay and Streak decay during window (intended trade-off: returning sessions read slightly lower than frozen `C_m`, preventing false Capacity High XP floods); MAY be set retroactively up to `7d` | N/A | Whole body; explicit start/end dates |
   | **Layoff Re-Entry (`≥ 42d` idle)** | Resets `A_m = 0`; `C_m` re-enters Cold Start dampener | Short Vacation windows do NOT count toward the 42d gap, EXCEPT any Vacation `≥ 42d` triggers Layoff Re-Entry automatically (biological detraining); 14-day gentle re-entry ramp suppresses false Capacity High XP floods | First session per Template sets new baseline | Automatic when qualifying idle gap `≥ 42d` |

### 2.2 Two-Tier Muscle Taxonomy, Nonagon Normalization & Sub-Region Balance
The system defines **9 canonical Major Muscle Groups**, each with a default **Whole-Body Target Capacity Share ($T_m$)** (summing strictly to `100%`, user-editable) for **Nonagon Skill Graph normalization** AND static biomechanical default **Sub-Region target shares** (summing to `1.0`, user-editable; never modified by unobservable ML):

| Major Muscle Group | Default Nonagon Target Share ($T_m$) | Sub-Regions & Default Target Share |
| :--- | :--- | :--- |
| **Legs** | `18%` | Quads `35%` · Hamstrings `25%` · Glutes `25%` · Calves `10%` · Adductors `5%` *(opt. Abductors)* |
| **Back** | `16%` | Lats `40%` · Upper Back `30%` · Traps `15%` · Lower Back `15%` |
| **Chest** | `13%` | Mid `45%` · Upper `40%` · Lower `15%` |
| **Shoulders** | `12%` | Side Delt `45%` · Rear Delt `35%` · Front Delt `20%` |
| **Cardio / Engine** | `12%` | Intensity Zones derived from relative intensity $\rho$ on the conditioning $A(R)$ curve in v1.0 (`Z2: ρ < 0.65` → `65%`, `Z3–4: 0.65–0.85` → `25%`, `Z5: > 0.85` → `10%`). Weekly stamina fill = `7d Cardio Acute Load / Cardio Weekly Capacity`. *(Upgraded to HR streams in v1.1.)* |
| **Core** | `8%` | Upper Abs `40%` · Lower Abs `30%` · Obliques `30%` |
| **Triceps** | `8%` | Long Head `45%` · Lateral Head `35%` · Medial Head `20%` |
| **Biceps** | `8%` | Long Head `40%` · Short Head `35%` · Brachialis `25%` |
| **Forearms** | `5%` | Brachioradialis `40%` · Wrist Flexors/Grip `40%` · Wrist Extensors `20%` |

* **Nonagon Skill Graph Normalization Formula:** Because raw 42-day Muscle Capacity ($C_m$) is not directly comparable across large and small muscle groups, each Nonagon vertex plots each muscle's actual share of total Capacity normalized against its target share $T_m$:
  $$N_m = \begin{cases} \min\!\left(\dfrac{C_m / \sum_{j=1}^{9} C_j}{T_m},\; 2.0\right) & \text{if } \sum_{j=1}^{9} C_j > 0 \\ 0.0 & \text{otherwise} \end{cases}$$
  where `1.0` equals exact target-share balance (and Branch Builder previews apply the same formula to projected cycle stimulus shares).

Sub-Region Target-vs-Actual comparisons MUST support **`7-day`**, **`42-day`**, and **`Season`** windows. Visual presentation (Body Map, Stick Figure Mode, Skill Badges, Nonagon Skill Graph, HP Bar) is specified in [v1 VISUAL_DESIGN.md](./v1%20VISUAL_DESIGN.md).

### 2.3 Exercises, Families, Versioning & Modular Measurement Profiles
* **Relaxed Family Variant Rule:** Variants within a Family MUST share the same core movement pattern and **Reactive metric**; **Anchor unit classes MAY differ** across variants (e.g., Barbell `lb`, Keiser `PSI`, and Bodyweight variants can coexist in one Family).
* **Curated Catalog & Discovery:**
  * Ships with `~200–250` predefined exercises + synonym dictionary; top `5–10` per Major Muscle Group enabled by default.
  * Supports **Two-Path Discovery**: (1) Muscle + Movement Verb (`press`, `row`, `fly`, `curl`, `extension`, `raise`, `pulldown`, `compound`) and/or Equipment, or (2) Name/Synonym typeahead.
  * **Gemini AI Assist** auto-injects any already-filled fields + freeform description + reference catalog benchmarks, querying both local catalog (enabled + hidden) and web-grounded Gemini to pre-fill Name, Family, AI-estimated Major/Sub-Region ratios, **relative Systemic Cost Factor** (benchmarked against existing exercises in the catalog), and Measurement Profile before user save.
  * Quick Search searches enabled exercises with a 1-tap `Show Hidden` chip; Bulk Enable/Disable toggles live in Exercise Library.
  * Includes **Soft Canonical Name Consolidation** (ignore / rename mine / batch-rename family) AND **Merge Exercises** (combining two duplicate Exercise entities by migrating historical set references cleanly into one canonical Exercise; merging two exercises with incompatible **Reactive metrics** MUST be blocked).
* **Exercise Versioning Rules:**
  * Editing with `0` commits mutates in place.
  * Editing **Major/Sub-Region Ratios, Measurement Profile, Family, or Systemic Cost Factor** on an Exercise with `≥ 1` commit creates a new immutable `Exercise Version`. Editing Setup Notes, Station Presets, Rest Timer, display name, or Hide state MUST NOT create a new version.
  * **Calibration Carry-Over:** Calibration (`s_{e,m}`, `k_e`) carries across minor ratio/Systemic-Cost version bumps, but resets to Tier 2 / Tier 0 cold calibration if the Measurement Profile Anchor unit class or Family changes incompatibly. Structural edits performed mid-workout create the new version for **future/unlogged sets only** without mutating already-logged sets.
* **Modular Measurement Profiles (`1 Anchor × 1 Reactive + 0..N Pinned/Tracked Metrics`):**
  * Profiles attach arbitrary modular dimensions (`Load`, `Reps/Throws`, `Duration/TUT`, `Distance`, `Incline`, `Speed`, `Level`, `Tempo`) while designating **1 Anchor ($A$)**, **1 Reactive ($R$)**, and **`0..N` Pinned/Tracked Metrics**.
  * Each distinct **Pinned Tuple** (e.g., `60s, 15 ft` vs. `60s, 20 ft` on Sandbag Throw) maintains its own curve baseline $A(R)$ so changing a pinned constant never corrupts prior curves.
  * **Per-Set Notes:** Sets support an optional freeform text note (preserving FitNotes `Comment` imports).
* **Canonical Effective Load Formula:**
  $$L_{\text{eff}} = \left(\text{raw\_input} \times \text{pulley\_ratio} + \text{base\_weight}\right) \times M_{\text{mode}} + L_{\text{bw}}$$
  * `Total`: $M_{\text{mode}} = 1$.
  * `Per-Hand` (bilateral dumbbells/handles): $M_{\text{mode}} = 2$.
  * `Unilateral` (single-limb): $M_{\text{mode}} = 1$ (per limb; logging symmetrical `10` records `10L / 10R` = `1` working set without `×2` tonnage multiplication). On asymmetric sets (`10L / 12R`), Stimulus uses mean reps `(L + R) / 2` and PR validation requires `min(L, R)` to meet the record.
  * Bodyweight exercises (`Bodyweight ± Relative Load`): $L_{\text{bw}} = \text{Bodyweight}_{\text{eff}}(\text{local\_date})$, computed as the **trailing 7-day moving average when `≥ 2` readings exist within the trailing 7 days**, falling back directly to the **most recent single recorded bodyweight** if `> 7 days` have elapsed since the last reading (or only `1` reading exists in the window). `raw_input` stores relative load (`0`, `+added`, `-assisted`).
* **Generalized PR Rule:** A Personal Record is defined per `(Exercise lineage, Pinned Tuple)` as either a new best **Anchor** at a given integer Reactive count $R$ (or higher $R$ at equal/higher Anchor) or a new best normalized $A_{1,e}$, compared in canonical SI units (`kg`, `m`, `s`) with an epsilon tolerance (`0.25 kg` / `0.5 lb`) so `lb ↔ kg` rounding never manufactures fake PRs. Applies uniformly across weight, PSI, isometric, tempo, and conditioning profiles.
* **Set Tag & Attribute Effect Matrix:**

| Attribute / Type | Set Stimulus | XP | Calibration | PR Eligible | Failure Inference | Streak Credit |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **`Working` (default)** | Full | Full | Yes | Yes | Yes | Yes |
| **`[W]` Warmup** | `0` | `0` | Excluded | No | Excluded | No |
| **`[D]` Drop Set** | Full (`0.75×` fatigue weight) | Full | Excluded from top-set $A_1$ | No | Excluded | Yes |
| **`RP` Rest-Pause / Myo-Rep** | Full | Full | Excluded from top-set $A_1$ | No | Excluded | Yes |
| **`Finisher` (row-level)** | Full | Full | Excluded (no detraining hit) | No | Excluded | Yes |
| **`Cut Short` (exercise override)** | Full for logged sets | Full for logged sets | Excluded | Yes (logged sets) | Suppressed | Yes |
| **Unilateral (`L/R`)** | Mean `(L+R)/2` (`1` working set) | `1` working set | Uses `min(L, R)` | Requires `min(L, R)` | Uses `min(L, R)` | Yes |
| **`0`-Rep Failed Attempt** | `0` | Triggers Exercise Failure outcome (scaled by exercise stimulus; `0 XP` if sole set) | Upper-bound cap on $A_1$ | No | Always Failure (`[F]`) | No (if sole set) |

  * **Failure Flag (`[F]`) Override & Auto-Set Rule:** The user can **always** manually toggle/override `[F]` on any set. During an active workout, automatic failure inference (on shortfall `actual < planned` or `0`) respects the matrix exclusions above (never auto-setting on `[W]`, `[D]`, `RP`, `Finisher`, or `Cut Short` exercises) and auto-sets `[F]` **at most once per set**; once the user manually clears `[F]`, later edits to that set MUST never re-set `[F]` automatically.

### 2.4 Generalized Decay Curve, Calibration & Prediction Engine
* **Unified Symbol & Parameter Set:**
  * Every Exercise operates on the universal power-law curve $A(R) = A_{1,e} \cdot R^{-k_e}$ over valid curve/recommendation bounds **`R ∈ [1, 30]`** for reps (normalized `10s` interval blocks for duration). The Prediction Engine MUST only ever **recommend** `R ∈ [1, 30]`, and decay curves / projection graphs plot strictly over `R ∈ [1, 30]` (displaying `∞` if a suggestion would exceed `30`). **Manual entry MUST accept any non-negative integer reps** (`0` for failed attempts, `31`, `100+`, etc.); completed sets with `R > 30` are **excluded from `k_e` / `s_{e,m}` curve fitting** (preventing extreme endurance outliers from distorting the `1–30` curve), clamp `R_eff = min(R, 30)` for Set Stimulus, and remain eligible for exact-rep PRs and history logging.
  * **Muscle Strength Index ($\text{MSI}_m$):** Defined as the current **Reference Exercise's** normalized $A_1$ for Major Muscle Group $m$ (in canonical load units).
  * **Canonical Stored Parameters:** Each Exercise stores per-muscle relative scale factor(s) $s_{e,m}$ (for every Primary muscle $m$ credited by $e$, handling multi-primary lifts such as Deadlifts) and movement endurance exponent $k_e$. Exercise capacity $A_{1,e}$ is **derived** as $\text{MSI}_m \cdot s_{e,m}$ (for multi-primary lifts, the limiting primary anchor muscle scales $A_{1,e}$).
* **Rolling 13-Week Reference Anchor & Continuity Rescaling:**
  * Selected per Major Muscle Group by **qualifying session count** over a rolling `13-week` window (ties broken by total working sets), with `+2` session **hysteresis** before switching incumbents (manually overridable in Calibration Inspector; Top 3 contenders displayed in Muscle Deep-Dive).
  * On re-anchor from old reference $r$ to new reference $r'$, rescale all $s'_{e,m} = s_{e,m} / s_{r',m}$ and set $\text{MSI}'_m = \text{MSI}_m \cdot s_{r',m}$ so $\text{MSI}_m$ continuity is preserved exactly.
* **Cumulative Intra-Session Fatigue & Adaptive Clamping:**
  * Intra-session fatigue $F(m)$ equals cumulative prior working `Set Stimulus` credited to muscle $m$ in the active session, attenuating predicted output via $\phi(F)$.
  * After each exercise/commit, EMA updates $s_{e,m}$ and $k_e$ with a wider **`±15%` clamp during the exercise's first 5 sessions** (rapidly correcting bad priors) and **`±5%` thereafter**.
* **Signal Precedence Table:**

| Signal | Feeds Set Stimulus? | Feeds Calibration? | Feeds Next Targets? | Precedence / Notes |
| :--- | :--- | :--- | :--- | :--- |
| **`0–10` Effort Slider** *(stored per session)* | No | No | Yes (Primary) | Maps `0→3.0 RIR / +0%` to `10→0.0 RIR / +4%`; mid-session changes affect future uncompleted rows only |
| **Per-Exercise RIR (`Easy 4+` / `Mod ~2` / `Hard 0–1`)** | Yes | Yes (Primary) | Yes | Applied to last working set (earlier sets back-inferred); `Easy` is lower-bound `RIR ≥ 4`; overrides quantitative inference for calibration/stimulus except `0-rep`, and MUST NOT silently toggle or mutate set `[F]` flags |
| **Quantitative Actual vs. Planned** | Yes (fallback if unrated) | Secondary (if unrated) | Yes (Live Layer) | Never overrides explicit user RIR except `0-rep` failure |
| **5-Tier Overall Workout Sentiment** | **Never** (does not alter Capacity) | Yes (`0.25×` weight) | Yes (light modulator) | Distinguishes peak days (*Happy + Hard*) from fatigued grinds (*Strained + Hard*) |

* **Prediction Engine (Tiers 0–2 + Live Adjustment Layer):**
  * **Tier 0 — Cold Start:** No compatible history → `"No baseline yet — log Set 1 to calibrate"`.
  * **Tier 1 — Direct Recent History:** Uses recent logs of exact Exercise + Pinned Tuple, adjusted for goal range, inter-session Freshness ($C_m - A_m$), intra-session fatigue $\phi(F)$, RIR history, and `0–10` Effort Slider.
  * **Tier 2 — Muscle-Index & Cross-Variant Scaling:** Computes $\text{MSI}_m \cdot s_{e,m} \cdot \phi(F)$ for exercises sharing a **compatible Anchor unit class** (e.g., load-to-load, PSI-to-PSI; blends stale history smoothly). Incompatible unit classes fall back to Tier 0 or Stimulus-scaled estimates.
  * **Live Adjustment Layer (Overlay):** Evaluates completed `Working` sets (ignoring `Warmup`/`Finisher`) and surfaces 1-tap suggestion chips on upcoming staged rows when output diverges by `≥ 2` reactive units; never silently overwrites staged rows.

---

## 3. Core User Journeys (Behavioral Requirements)

*(Visual layouts, animations, and gesture timings are specified in [v1 VISUAL_DESIGN.md](./v1%20VISUAL_DESIGN.md) and [v1 INTERACTION_SPEC.md](./v1%20INTERACTION_SPEC.md).)*

### CUJ 1 & 2: Active Workout Canvas, Workout Templates & Branches
* **Start Flow:** Launching a workout opens the **Workout Template Picker** displaying **`Next Expected Template`**, **`Best Fit Template`** (highest Freshness / Neglect priority), the **`0–10` Effort Slider**, plus `Plan with AI / Local`, `Copy Commit`, and `Blank Slate`. Having **no active Branch** MUST be valid (allowing standalone Workout Templates, Blank Slate, or AI sessions). Starting and finishing a subsequent workout on the **same `local_date` in the same timezone** appends it as a new Segment onto that day's existing Commit.
* **Active Set Actions:** Users MUST be able to: (1) complete a set as-planned via **press-and-hold (`~150–200ms`)** on the right-edge achieved-value box (`[6]`), (2) complete with a custom achieved value via **short tap** on `[6]` (auto-flagging `[F]` at most once on eligible non-excluded sets on shortfall or `0`, always user-overridable), (3) un-complete (undo) a set via the exact same **press-and-hold** on the completed box (**no undo snackbar**), (4) edit any metric inline, (5) toggle `[W]`/`[D]`/`[F]`/`Finisher`/`RP` attributes, (6) split/unsplit unilateral `L/R` (press-and-hold on the row's reactive metric + slide), (7) delete a set (with 5s undo snackbar), (8) swap a set/exercise, (9) reorder sections/rows and merge/unmerge Superset Groups, and (10) access every swipe/hold action via a visible `⋮` menu.
* **Rest Timer:** Global default in Settings + per-exercise override. Runs as an Android Foreground Service on a monotonic clock. **Always fires after every completed working set**, including every member of a merged Superset Group (supporting non-alternating sequences such as `A-A-B-B`), and intentionally **does NOT fire after `[W]` Warmup sets**.
* **Pause & Exit Rules:** Backgrounding the app MUST NOT pause the workout. Explicitly pausing back to Today keeps both Rest Timer and Elapsed Timer running until any active Rest Timer hits `0:00`, then automatically pauses the Elapsed Timer.
* **Exercise Bottom Scrim:** Tapping an Exercise Header Text or `+ Add Exercise` opens the unified Exercise Setup & History Scrim containing: per-exercise Rest Timer (edits Draft only; writes back only via `"Update Workout Template"` on Debrief), Station Badge, Setup Notes, Quick-Add Pills (`Warmup`, `Warmup Ramp`, `Strength`, `Endurance`, `Last Set`), live ghost inputs + `% Overload` delta, same-muscle Projection Graph, tap-to-copy Multi-Day History, Rep-Max PR table, 1RM trend, Calibration Card, and Version History Sidebar.
* **Draft Isolation:** Mid-session changes (including Rest Timer pill edits) mutate today's Draft only; a single **"Update Workout Template"** checkbox on Debrief writes back layout, set counts, supersets, and rest overrides (never weights).

### CUJ 3: Manual Template/Branch Builder & Competing Planners (Local + Gemini)
* **Manual Builder:**
  * **Workout Template Schema:** Name and an ordered list of **exact Exercises OR auto-filling Muscle Slots** (neglect-aware auto-fill on load with 1-tap swap), **renameable section headers** (showing custom title above canonical exercise name), target set counts, Reactive goal ranges, rest overrides, superset links, and warmup flags.
  * **Branch Schema:** Named collection of strictly **`2–7` Workout Templates**, displaying a live **Nonagon Skill Graph** + Sub-Region balance preview with automated balance suggestions, and optional per-muscle Focus overrides.
* **Competing Planners (Online & Offline):** Single-Workout Planner MUST display a **local deterministic Neglect/Capacity pick side-by-side with Gemini** even when online (and seamlessly offline), honoring `Enabled Only` vs. `Full Catalog + Web`, duration estimates (`Σ(sets × 45s) + Σ(rest) + 2 min/ex`), and follow-up refinement / lock-and-reroll.
* **AI Branch Architect:** Outputs either a **Branch Skeleton** (muscle pairings + progression across `2–7` Templates) or a **Complete Branch** (Templates + exercises + targets). Gemini auth uses a user-entered API key stored encrypted via Tink AEAD backed by Android Keystore (API-key-only in v1.0) and sends **only anonymized structured summaries** (no PII or raw logs).

### CUJ 4: Smart Swap Flow
* Ranks replacements by Primary Muscle & Sub-Region match with a **`% Overlap`** score, filter chips (`Same Family`, `Same Sub-Region`, equipment), and Tier 1/2 calibrated targets.
* On the **confirmation screen**, user picks **`This Set Only`** vs. **`Remaining Sets (in this exercise)`** (permanent Workout Template updates occur only on Commit Debrief). Swapping inside a merged superset inherits the group link; completed sets remain untouched.

### CUJ 5: Post-Workout Debrief & Commit Summary
* **Immediate Raw Commit on Finish (`PENDING_DEBRIEF`):** Tapping **`DONE!`** or **`Finish Workout`** immediately and durably saves the raw workout (Commit / `CommitSegment` / `CommitSection` / `CommitExercise` / `CommitSet` — appending a new `CommitSegment` onto today's existing `Commit` when on the same `local_date` and timezone), stops timers, clears the Draft, marks `finalization_status = PENDING_DEBRIEF` and `lootbox_opened = false`, and opens the **Post-Workout Debrief** (no countdown/time limit). **No XP ledger entries, Set Stimulus, Session Loads, Calibration updates, or Template Completion writes occur yet.**
* **Debrief Optional Inputs (Durable Per-Answer Persistence):** Captures optional unanswered per-exercise Effort/RIR pills, **5-Tier Overall Fatigue Sentiment**, optional commit note, and unified **"Update Workout Template"** checkbox. Each answer is **persisted immediately to the segment as it is entered** so nothing is lost on a crash.
* **Single Atomic Finalization on Debrief Close:** Closing the Debrief—whether **intentionally** (user finishes/closes Debrief) or **accidentally** (app crash / process death, handled by the Lazy Catch-Up Pass on next app open)—runs **finalization once and atomically**: computes and freezes Set Stimulus (using pre-finalization calibration), PR events, Session Loads / `% of Expected` / Capacity Highs, Template Completion + Branch Cycle state, Calibration + Calibration Diff, XP & Ledger (including per-day aggregation delta-XP for appended segments), Level updates, and `"Update Workout Template"` write-back (if checked), using fallbacks (e.g., `2.0 RIR`) for any unanswered inputs, and sets `finalization_status = FINALIZED`.
  * On **intentional close**, finalization runs and immediately presents the **Loot Chest** & finalized Commit Summary (viewing the reveal sets `lootbox_opened = true`).
  * On **accidental close (crash)**, the next app open's Lazy Catch-Up Pass finalizes the `PENDING_DEBRIEF` segment (without popping up the Loot Chest automatically), leaving `lootbox_opened = false` so Today Hub surfaces it as a **`Pending Lootbox`**. `lootbox_opened` tracks **only** whether the reveal animation was viewed—it never gates inputs or XP.
  * Unfinalized (`PENDING_DEBRIEF`) segments do **NOT** count toward Levels, Streak, Weekly Close, or Today Hub totals until finalized; starting a new workout while a segment is still `PENDING_DEBRIEF` finalizes that pending segment first.
* **Post-Finalization Edits & History Access:** Once finalized, any further edits go through **`git commit --amend`** (delta ledger entries). The Debrief + Loot Chest remain permanently re-accessible from Workout History (read-only for XP, with an `Amend Commit` entry point). Once closed, continuing to train requires starting a new workout (which appends to today's Commit if same date & timezone).

### CUJ 6: Data Lab, Workout History, Retroactive Logging & FitNotes Import
*(Exact screen layout between Analytics, History, and Character remains intentionally high-level for UI iteration; required data views are normative below.)*
* **Overview & Whole-Body:** Pinned Custom Charts, **9-Muscle Nonagon Skill Graph** (normalized relative to target share $T_m$), Dual-Layer Body Heatmap, and **Exercise Contribution Graph** (keyed by daily `Session Systemic Load` with XP metadata, showing Recovery Mode bands, clickable day cells, and a **Past Quarterly Rewinds** link).
* **Muscle Group Deep-Dive:** View-time normalized Hero Combination Chart (`MSI`, Weekly Capacity, Volume, Effort + 1-tap **`"Overlay Bodyweight"`** toggle), Strength-Endurance Decay Curve (`R ∈ [1, 30]`), Sub-Region Balance Bars (`7d` / `42d` / `Season`), **Top 3 Contending Reference Exercises (rolling 13-week window)**, Exercise Rotation Mix, **Sub-Tabs for Top Exercises + Search** drilling into Per-Exercise Detail/PRs, L/R Asymmetry Card, Workout Density (`Effective Working Tonnage ÷ (elapsed_minutes + 0.75)`), and Calibration Inspector.
* **Workout History & External Import:** Reverse-chronological Commit Feed (filter chips + Calendar toggle), Commit Detail (`Copy to Today`, **`git commit --amend`**, **`View Debrief / Replay Loot Chest`**, `Delete` [hard delete with reversing ledger deltas]), **`+ Log Past Workout`** (floating local date + synthetic timestamps; back-logged dates prior to the active Cycle start do not mutate the active Cycle), and **`Import from External`** (interactive **FitNotes Import Wizard** supporting **both native `.fitnotes` SQLite backups AND FitNotes Workout + Body Tracker CSV exports**, importing Bodyweight only and ignoring other body tape measurements).
* **Custom Chart Builder & Insights:** Single/dual-axis plotter (`MSI`, `Capacity`, `Est. 1RM`, `Raw Weight/Reps`, `Volume`, `Bodyweight`, `Sentiment`, `Density`, `XP`) pinnable to Today; Auto-Mined Insights gated by `$N \ge 10$` commits/bucket.

### CUJ 7: Manual Bodyweight Tracking
* 1-tap manual Bodyweight entry on Today & Character. Uses `Bodyweight_eff` (7-day MA when `≥ 2` readings within 7d; otherwise last single recorded weight) for relative-load exercises and feeds the `"Overlay Bodyweight"` toggle on Muscle Hero Charts.

### CUJ 8: First Launch, Settings & Quarterly Rewind
* **First Launch:** Drops straight onto Today with zero onboarding gate (`lb`, top `5–10` exercises/muscle enabled).
* **Settings (`⚙️`):** **Metric / Imperial Units Toggle at root level**, Week-Start Day (default Monday), Global Default Rest Timer, Media-Channel Audio & Vibrate Config, Optional Age & Sex (for Capacity floors), Unified Versioned Full-Data File Export & Import (Overwrite Restore via Android system file picker), Gemini API Key, and Stick Figure Mode.
* **Quarterly Rollover:** Hard reset of Seasonal Levels to `1` on Quarter Day 1 + archived **Quarterly Rewind** accessible beside the Exercise Contribution Graph and inside Character.

---

## 4. Gamification Rules *(All Numeric Values in [v1 XP_ECONOMY.md](./v1%20XP_ECONOMY.md))*

* **Centralized Config Requirement:** Every XP constant, curve exponent, threshold, and multiplier MUST live in one centralized config file mirroring [v1 XP_ECONOMY.md](./v1%20XP_ECONOMY.md). The `~70–75%` Effort XP share is a **tuning target on the reference session** (not a hard runtime constraint).
* **Buckets & Allocation (All Workout Bonuses Effort/Capacity-Scaled):**
  * **Anti-Farming & Single-Pass Scaling Rule:** Every workout-based bonus MUST scale with actual `Set Stimulus` / Session Capacity (`r`) so adding many low-effort exercises cannot farm flat bonuses, while applying Session Capacity scaling ($M_{\text{cap}}$) in a **single pass** (with marginal-only overtraining tapering above `r = 1.50`) to prevent harsh double-scaling drop-offs at the tails.
  * **Bucket A (Workout Effort XP):** Credits both **Per-Muscle XP** (Seasonal + Lifetime) and **Overall Athlete XP**. Includes:
    * *Stimulus-Scaled Working Sets* (`18 XP` / normalized Stimulus Unit across Primary `1.0×` & Secondary `0.25–0.5×`).
    * *Exercise Outcome Bonus (Success vs. Failure — Stimulus-Scaled):* Evaluated once per completed exercise and scaled by that exercise's normalized stimulus (`S_ex_norm = min(S_ex / 3.0, 1.5)`):
      * **Exercise Success** *(completed all planned working sets without failing short)*: **`+20 XP × S_ex_norm`**.
      * **Exercise Failure** *(at least 1 verified failure set `[F]` on that exercise)*: **`+15 XP × S_ex_norm`** on the 1st failed exercise, scaling down to a **`+10 XP × S_ex_norm` floor** on subsequent failed exercises (applies across all exercises, strictly below full Exercise Success).
    * *Single-Pass Session Capacity Adjustment:* Base Set XP + Exercise Outcome Bonuses pass through the single $M_{\text{cap}}(r)$ curve (marginal-only taper above `r = 1.50`).
    * *Performance Crits (Un-farmable):* *Progressive Overload / PR Crit* (max `1`/exercise/commit) & *Capacity High Crit* (max `1`/muscle/commit).
  * **Bucket B (Nominal, Consistency & Balance XP):** Credits **Overall Athlete XP** (Seasonal + Lifetime) ONLY—keeping Muscle Levels pure physical stimulus indicators. Includes:
    * *Daily Commit Streak* (personal free-rest grace derived from 42d cadence, `min 1` / `max 3` free days; exponential decay `× 0.65`/day past grace; hard reset on day `8+` consecutive missed days; frozen in Vacation/Deload).
    * *Effort-Scaled Session Feedback Bonus* (capped session budget distributed proportionally by exercise Stimulus share + sentiment + all-completed bonus, scaled by `min(r, 1.0)` so low-effort exercise spam cannot inflate feedback XP).
    * *Multi-Muscle Session Bonus* (2nd & 3rd Primary groups, each requiring `≥ 25%` expected Session Muscle Load to prevent 1-set gaming; capped at 3).
    * *Sequential Template Bonus* (in-order within same active Branch; **committing** a workout from a different Branch breaks the previous Cycle's sequence and switches the active Branch to the committed Branch—merely activating a Branch does not break sequence), *Branch Completion Bonus* (scaled by **actual balance achieved over the completed Cycle** across all `2–7` Templates), and *Sequential Branch Bonus* (extra bonus when `sequence_intact = true`).
    * *Non-Zero All-Muscles Bonus* (awarded at week close if all 9 groups maintain `C_m ≥ active_threshold`), *Sub-Region Balance Bonus* (reducing 42d L1 error by `≥ 2%`, max `1×`/muscle/week), *Shake Off the Rust* (Neglect A:C `< 0.25` raised to `≥ 50%` session load, max `1×`/muscle/14d), *High-Density Superset Efficiency* (merged superset + density `≥ +10%` above 42d median), *Smart Improviser* (swapped exercise `≥ 80%` predicted load, max `1×`/commit), *First Commit of the Week* (anchored to Settings week-start day), *Bodyweight Check-In* (flat once/local day, credited immediately outside commits via toast + Character ledger), and *Recurring/One-Off Achievements* (e.g., `"I'm Gonna Be"` every `500 mi`).
* **Multiplier Stacking:** `Well-Rounded` and `Overload Momentum` sum additively (capped at `1.20×`) and apply **exclusively to Bucket A (Effort XP)**.
* **Same-Day Sessions (Same-Timezone Append & Per-Day Aggregation):**
  * Starting and finishing another workout on the **same `local_date` AND same timezone (`utc_offset_minutes`/IANA zone)** appends it as a new **`CommitSegment`** onto that day's existing `Commit` (rather than creating a separate Commit). Finishing a workout on the same `local_date` in a **different timezone** creates a separate `Commit`. If any prior segment is still `PENDING_DEBRIEF` when starting a new workout, it is finalized first.
  * Across all **finalized** segments and/or commits sharing a `local_date`, XP aggregates per day at finalization—awarding **delta-XP** on each appended segment or subsequent commit so total day XP matches a single combined session (while two micro-sessions on *separate* days still earn less than one full session), with each appended segment getting its own Loot Chest for its delta-XP. Unfinalized (`PENDING_DEBRIEF`) segments do not count toward Levels, Streak, Weekly Close, or Today Hub totals until finalized.
  * When two distinct Workout Templates are executed on the same `local_date` (whether appended as segments or separate commits across timezones), **Template Completion (`≥ 80%`, or `≥ 50%` Deload, or Tier 0 auto-complete) stays evaluated per segment/commit at finalization** against that Template's `(Template, muscle)` baseline, while the **day's Systemic XP baseline** for $M_{\text{cap}}(r)$ is the **sum of each distinct Template's expected systemic baseline** finalized that day (or `max` if the exact same Template is run twice).
* **Level Curves & Strict XP Sync:** Four distinct infinite tracks defined in [v1 XP_ECONOMY.md](./v1%20XP_ECONOMY.md): Seasonal Muscle, Lifetime Muscle, Seasonal Athlete, Lifetime Athlete. **Displayed Levels (both Seasonal and Lifetime) MUST always stay strictly synchronized with total XP**—including dropping downward if a `commit --amend` or hard Delete reduces total XP below the current level threshold.

---

## 5. System Architecture Contracts, State Machines & Edge Cases

### 5.1 High-Level Spokes & Data Ownership
* **Today Hub:** Start/Resume trigger, Pending Lootbox entry point, Active Branch summary, Character summary (Body Map / Nonagon / HP Bar / Bodyweight / Athlete XP — also opens Canonical Sub-Region Overlay and returns to Today Hub), Pinned Charts, Contribution Graph.
* **Active Workout Spoke:** Draft state, Set Stream, Timers, Prediction Engine, Unified Exercise Bottom Scrim.
* **Data Lab & History Spoke:** View-time normalized charts, Muscle Deep-Dives, Per-Exercise Detail, Commit History (with re-accessible Debriefs / Loot Chests), Retroactive Logging, FitNotes Import (`.fitnotes` & CSV), Custom Charts, Insights.
* **Character Sheet Spoke:** Athlete Hero Header, 9-Muscle Skill Grid (opens Canonical Sub-Region Overlay and returns to Character Sheet), Bodyweight Log, Achievements, Loot History & Past Quarterly Rewinds.
* **Branches & Templates / Exercise Library Spokes:** Manual & AI Builders, Catalog visibility, Versioning, Merge & Consolidation, Station Presets.
* **Settings Spoke:** Root-level Units, Week-Start Day, Rest/Audio, Age/Sex, Unified Versioned Full-Data File Export/Import (Overwrite Restore), Gemini API Key, Stick Figure Mode.

### 5.2 Timezone, Data Classification, Recomputation & Backup Rules
* **Immutable `local_date` Rule:**
  * Every Commit and Bodyweight Record stores `timestamp_utc`, `utc_offset_minutes` (and IANA zone ID), and an **immutable `local_date`** derived at creation/commit time.
  * **All gameplay logic** (streaks, daily/weekly caps, contribution graph cells, Season boundaries, `Bodyweight_eff` alignment) MUST key off `local_date`—never shifting retroactively when the user travels across time zones.
  * Imported FitNotes sessions store floating `local_date` with ordered synthetic intra-day timestamps when imported from date-only CSVs (or actual `WorkoutTime` start/end timestamps when present in `.fitnotes` SQLite backups).
* **Lazy Catch-Up Processing on App Open:**
  * All deferred finalizations and time-based background state transitions execute via **one deterministic Lazy Catch-Up Pass on app open/foreground** (and prior to any new workout start, commit, or analytics read), strictly in chronological order:
    1. **Finalize `PENDING_DEBRIEF` Segments First:** Any segment left `PENDING_DEBRIEF` after an accidental close/crash finalizes atomically using whatever Debrief inputs were persisted (fallbacks for unanswered fields), setting `finalization_status = FINALIZED` and leaving `lootbox_opened = false` (so Today Hub surfaces `Pending Lootbox`) **strictly before** any daily, weekly, or quarterly rollover for that segment's `local_date`.
    2. **Daily / Weekly / Quarterly Rollovers:** Process missed days, weeks, and quarters in order—daily 42d/7d EWMA rollovers, Deload auto-expiration, Injury 14-day check-in flags, Streak decay/reset & Layoff Re-Entry detection, Weekly Close (`Non-Zero All-Muscles Bonus` `WEEKLY_CLOSE` ledger award on Week-Start Day boundaries), and Quarterly Rollover (immutable Rewind snapshot generation, Seasonal Level reset to Lv. 1, and Today Hub banner).
* **Stored / Derived / Frozen Classification Table:**

| Data Category | Classification | Rule |
| :--- | :--- | :--- |
| Raw Sets, Attributes, Notes, Units, Station snapshots, Exercise Versions, Bodyweight Records, `0–10` Slider, Debrief Inputs (Per-Exercise RIR, 5-Tier Sentiment, Commit Note, Update-Template flag), `finalization_status`, `lootbox_opened`, Recovery Windows | **Stored (Source of Truth)** | Raw workout structure persisted durably on finish (`PENDING_DEBRIEF`); each Debrief input persisted as entered while `PENDING_DEBRIEF`; after finalization, raw logs & inputs are editable only via explicit `commit --amend`. |
| Set Stimulus, Session Muscle Load, Session Systemic Load, Template Completion status, XP Ledger Entries, PR Events, Calibration Snapshot | **Frozen at Finalization** | Computed and written atomically **once at Finalization** (when Debrief closes intentionally, during Lazy Catch-Up after crash, on Retro Save, or during Batch Import — **not** at workout finish); prevents calibration drift from silently mutating historical XP or baselines. |
| Muscle Capacity (42d), Acute Load (7d), Freshness, Neglect A:C, MSI, View-Time Normalized Charts, Nonagon, Sub-Region Bars, Insights | **Derived (Recomputable)** | Computed deterministically from Stored/Frozen finalized history; charts apply current best calibration at view time (with raw toggle). |
| Prediction Telemetry (`predicted_A`, `predicted_R`, `tier`, `actual_A`, `actual_R`, `effort_slider`, `F(m)`, `rir_feedback`) | **Stored (Append-Only Log)** | Written on set completion for offline accuracy evaluation and backtesting. |

* **Retroactive Cascade Policy:**
  * **Amend / Hard Delete / Log Past Workout:** Applies to finalized Commits (`git commit --amend` is the sole edit path after finalization). Recomputes that commit's Stimulus, PRs, XP, and—if the edit flips a Workout Template across its completion threshold (`≥ 80%`, or `≥ 50%` Deload) on a commit dated `≥ active_cycle.started_local_date`—recomputes that **Cycle's Template state (`pending` ↔ `complete`) and `sequence_intact` flag**, appending **delta Ledger Entries** (e.g., `−45 XP`, including any affected Sequential or Branch Completion bonuses). Deleting a Commit performs a **hard delete** of the Commit and its child segments/sections/exercises/sets while retaining reversing append-only delta Ledger Entries. Displayed Levels (Seasonal & Lifetime) recalculate immediately from total XP. Later unrelated commits' frozen XP awards are **NOT** retroactively rewritten; derived analytics (42d Capacity, charts, calibration) recompute forward deterministically.
* **Data Portability & Backup (v1.0):**
  * Supports **Export All Data** (one **versioned full-data JSON file** carrying `schemaVersion`, strictly excluding API credentials, saved to any user-selected destination via Android's Storage Access Framework system file picker—natively supporting local storage, Google Drive, etc.) and **Import / Restore Data File** (overwrite-only restore that fully validates schema & integrity before touching Room, rejects unsupported newer `schemaVersion`s, migrates older `schemaVersion`s forward, stops any active Draft/Timer, replaces DB, and rebuilds the derived cache). *(Automatic cloud sync & UUID-keyed Safe Merge deferred to [v1.1 PRD.md](./v1.1%20PRD.md).)*

### 5.3 Engine I/O Contracts

| Engine | Trigger | Inputs | Outputs |
| :--- | :--- | :--- | :--- |
| **Capacity Engine** | On **Segment Finalization** (Debrief close / Lazy Catch-Up / Retro Save / Batch Import) / Amend / Hard Delete / **Lazy Catch-Up Pass (Daily Rollover)** | Completed working Sets, Exercise Versions, Systemic Cost, Recovery Windows, Prior 42d/7d EWMAs | Frozen Set Stimulus, Session Muscle/Systemic Loads, `% of Expected`, Capacity High flags, updated $C_m$, $A_m$, Freshness, Neglect A:C |
| **Prediction Engine** | On Load Template / Add Exercise / Edit Metric / Set Complete | Exercise Version, Pinned Tuple, History, $\text{MSI}_m$, $s_{e,m}$, $k_e$, $F(m)$, Freshness, `0–10` Slider, Deload/Injury flags | Tier `0–2` Anchor/Reactive targets (`R ∈ [1, 30]`), Quick-Add pills, `% Overload`, `∞` flag, Live Adjustment suggestion chips |
| **Calibration Engine** | On **Segment Finalization** (Debrief close / Lazy Catch-Up / Retro Save / Batch Import) / Amend | Completed working Sets (`R ≤ 30` for curve fitting), Persisted RIR (or `2.0` fallback), Overall Sentiment, $F(m)$, current $s_{e,m}$, $k_e$, 13-week Reference counts | Updated $s_{e,m}$, $k_e$, optional Reference re-anchor & rescale, Calibration Diff summary |
| **XP & Ledger Engine** | On **Segment Finalization** (Debrief close / Lazy Catch-Up / Retro Save / Batch Import) / Amend / Hard Delete / Bodyweight Log / **Lazy Catch-Up Pass (Weekly Close & Quarterly Rollover)** / Achievement | Frozen Loads, Crits, Exercise Success/Failure outcomes, Streak state, Branch Cycle state, Multipliers, `XP_ECONOMY` config | Append-only Ledger Entries, Seasonal & Lifetime Muscle/Athlete XP & Level updates, Loot Chest receipt, Quarterly Rewind Snapshot |

### 5.4 State Machines

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> Draft : Load Template / Blank / AI / Copy
    Draft --> Active : Complete Set 1 (Elapsed timer starts)
    Draft --> Discarded : Discard Draft
    Active --> Paused : Pause to Hub (pauses once Rest hits 0)
    Paused --> Active : Resume from Hub
    Active --> Committed : Tap DONE / Finish Workout (Persists raw Segment as PENDING_DEBRIEF; opens Debrief)
    Active --> Discarded : Discard Workout
    Draft --> Stale : Inactivity > 18h
    Active --> Stale : Inactivity > 18h
    Paused --> Stale : Inactivity > 18h
    Stale --> Committed : Commit Past Sets (Persists raw Segment on original local_date as PENDING_DEBRIEF; opens Debrief)
    Stale --> Draft : Carry Forward Unlogged Plan to Today
    Stale --> Discarded : Discard Stale Draft
    Committed --> [*]
```

* **Post-Commit Debrief Finalization & Pending Lootbox Behavior:** Debrief is NOT a resumable workout state—tapping `DONE!` / `Finish Workout` immediately persists the raw workout (`finalization_status = PENDING_DEBRIEF`, `lootbox_opened = false`) with zero XP written yet, and opens Debrief where each optional input persists immediately as entered. **Finalization runs once and atomically when Debrief closes**: on intentional close, engines finalize once (`finalization_status = FINALIZED`) and present the Loot Chest (`lootbox_opened = true` once viewed); on accidental close (crash/kill), the next app open's Lazy Catch-Up Pass (or starting a new workout) finalizes the `PENDING_DEBRIEF` segment first with whatever inputs were persisted (fallbacks for the rest) and leaves `lootbox_opened = false` so Today Hub surfaces a **`Pending Lootbox`** entry point. `lootbox_opened` tracks only whether the reveal animation was viewed—it never gates inputs or XP. Unfinalized segments do not count toward Levels, Streak, Weekly Close, or Today Hub totals until finalized. Once finalized, edits go strictly through `commit --amend`, and Debrief + Loot Chest remain re-accessible read-only from Workout History (with an Amend entry point). Starting another workout afterward creates a fresh Draft (which appends as a new `CommitSegment` upon finish if on the same `local_date` and timezone).
* **Branch Cycle State Machine:**
  * **Cycle states:** `Open` → `Closed` either automatically when every Workout Template in the Branch (`2–7` Templates) is `complete` or `skipped` (awarding Branch Completion Bonus only if `0` Templates were `skipped`), OR manually via **`Reset Cycle`** (`Open → Closed`, `0` Completion Bonus, triggers spilled-XP animation); closing immediately opens a fresh `Open` Cycle.
  * **Template states within Cycle:** `pending` → `complete` (when committed from Template with all targeted muscles `≥ 80%` expected load, or `≥ 50%` in Deload; Tier 0 first-ever run sets baseline and marks `complete`, except sole `0`-rep sets) OR `skipped`. Back-logging a past workout dated before `active_cycle.started_local_date` MUST NOT mutate the active Cycle's state.
  * **`sequence_intact` flag:** Starts `true`; becomes `false` if a Template is completed out of list order, skipped, or when a workout from a *different* Branch is **committed** (merely activating/switching a Branch in UI does NOT break `sequence_intact`). Upon committing a workout from a different Branch, the **committed Branch becomes the active Branch** and its open Cycle becomes the active Cycle. An **off-branch Blank/AI/Copy/standalone-Template workout** does NOT break `sequence_intact` or change the active Branch; a **failed (`<80%`) attempt** leaves the Template `pending` (allowing re-attempt without breaking sequence); **re-attempting an already-complete Template** is always allowed and keeps `sequence_intact` unchanged.
  * **"Next Expected Template":** First `pending` Workout Template in list order.
  * **Mid-Cycle Edits:** Adding/removing a Template updates the open Cycle (`new Template = pending`); editing a Template via `"Update Workout Template"` preserves `(Template, muscle)` baselines for retained muscles and initializes Tier 0/global fallback for newly added muscles.
  * **Targeted Major Muscle Groups:** Derived automatically from the Template's exercises/slots whose primary credit is `1.0`. Unfilled Muscle Slots auto-fill neglect-aware on Draft creation.
  * **Stale Draft Rule:** A Draft becomes `Stale` after **`18 hours` of inactivity** (not midnight, protecting 23:30–00:45 sessions). Prompts use the draft's actual date (*"Draft from Nov 24"*): **(1) Commit Logged Sets & Copy Remaining Plan to Today** (only when both logged and unlogged sets exist), **(2) Commit Logged Sets Only**, **(3) Carry Forward Plan to Today** (0 logged sets), or **(4) Discard**.

### 5.5 Edge-Case Rules (Normative)
1. **Bodyweight Missing / Excess Assistance / Backfill:** If no Bodyweight exists on a bodyweight exercise, prompt 1-tap weight entry (falling back to relative-only display until logged). Effective load MUST clamp at a floor of `0` if assistance exceeds bodyweight. Backfilling past bodyweight recomputes derived `Bodyweight_eff` for charts without rewriting frozen past XP.
2. **Same-Day Multiple Workouts (Same vs. Different Timezone):** Allowed. Finishing another workout on the **same `local_date` and same timezone** appends a new `CommitSegment` to that day's `Commit`; finishing on the same `local_date` in a **different timezone** creates a separate `Commit`. Both follow Per-Day XP Aggregation on `local_date` (delta-XP on later segments/commits) and evaluate Template completion & Branch Cycle progress per segment/commit once per distinct Template.
3. **Hiding / Deleting Referenced Exercises:** Hiding an Exercise removes it from Quick Search only (never breaking existing Templates or history). Deleting an Exercise with `≥ 1` commit is forbidden (only **Hide** or **Merge** allowed); deleting an unused Exercise referenced by a Template prompts removal or replacement.
4. **Amend / Log Past Workout in a Closed Season:** Credits Lifetime XP (and updates Lifetime Level) + updates derived charts/baselines; MUST NOT reopen closed Seasonal Levels or mutate archived Quarterly Rewinds (displays `"Historical Season — Lifetime XP updated"`).
5. **FitNotes Import (`.fitnotes` SQLite Backup & CSV), Deduplication, Warmup Inference & Measurement Filtering:** Supports **both** FitNotes' native `.fitnotes` SQLite backup (carrying workout logs, embedded bodyweight, `WorkoutTime` start/end timestamps, `WorkoutComment` commit notes, per-set `Comment`s, exercise setup notes/rest/increments, and `WorkoutGroup` supersets) AND FitNotes Workout / Body Tracker CSV exports. Deduplicates overlapping imports against existing commits via `(local_date, canonical_exercise, raw_weight, reps)` set-bag fingerprinting. Infers leading lighter sets (`< 65%` of session top weight for that exercise) as `[W]` Warmup (editable in the Import Wizard) before computing retroactive Capacity/XP. Non-bodyweight body tape measurements in `.fitnotes` (`Measurement`/`MeasurementRecord`) or Body Tracker CSVs MUST be ignored.
6. **2-Year Retroactive Import Behavior:** Replays history silently in batch—finalizing each imported segment immediately (`finalization_status = FINALIZED`, `lootbox_opened = true`), populating Lifetime Levels, historical Capacity curves, and **current-quarter Seasonal Level** without firing hundreds of Loot Chest animations or generating retroactive past Rewinds; displays one concise **Import Summary Card**.
7. **Season Rollover With Active/Paused Draft:** Attributed strictly to `local_date` of `first_set_timestamp`; if `0` sets were logged before rollover, attributes to the new Season.
8. **Timers Across Reboot / DST / Clock Change:** Foreground Service timers MUST use a monotonic clock (`SystemClock.elapsedRealtime()`) paired with persisted UTC epoch checkpoints on reboot.
9. **Gemini Failures / Offline Mid-Plan:** Invalid API key, quota exhaustion, or network drop MUST fail gracefully with an inline banner while keeping the **Local Deterministic Planner** and manual forms 100% functional.
10. **Unit Toggle vs. Unit-Specific Achievements:** All tonnage/distance achievements evaluate in canonical SI units internally and localize display labels (`100k lb` ↔ `45k kg`; `500 mi` ↔ `800 km`) without double-awarding on unit switch.
11. **Power-Law Boundary Cases & High-Rep Manual Entry:** Prediction recommendations and decay curves/graphs are strictly bounded to `R ∈ [1, 30]` (suggestions exceeding `30` display cheeky `∞`). Manual entry MUST accept any non-negative integer reps (`0` for failed attempts, `31`, `100+`, etc.); sets with `R > 30` are excluded from `k_e` / `s_{e,m}` curve fitting and clamp `R_eff = min(R, 30)` for Set Stimulus. $R = 1$ evaluates cleanly to $A(1) = A_1$; isometric durations map into normalized `10s` reactive blocks.
12. **Sole `0`-Rep Working Set:** Can be committed as a valid log (`≥ 1` set), but produces `0` Stimulus (`0 XP` since Exercise Failure scales with stimulus) and does **NOT** earn Streak credit or Template completion.
13. **Workout Density Duration Inclusion:** Elapsed workout duration for Density includes an estimated `45s` pre-set credit for Set 1 (`Density = Effective Working Tonnage ÷ (elapsed_minutes + 0.75)`).

### 5.6 Engine Portability & External Tuning Note
* All core domain models, contracts, pure math engines (`Capacity`, `Prediction`, `Calibration`, `XP`), and use cases MUST remain pure Kotlin/JVM libraries with zero Android SDK dependencies so an external JVM tuning/backtesting app can consume them directly.
* In-repo automated tests verify FitNotes import fidelity, deduplication, and domain invariants using **synthetic** fixtures only (real `.fitnotes` backups in `training_data/` remain gitignored PII and are never copied into the repository).

---

## 6. MVP Cut Line (MoSCoW)

* **Must Have (v1.0 Core):** Offline local DB with UTC + offset + immutable `local_date` + Lazy Catch-Up Pass on App Open; 9-group Taxonomy + Target-Share Normalized Nonagon + Sub-Region Balance (`7d`/`42d`/`Season`); Curated Catalog (~200–250, Two-Path discovery, Versioning, Merge with incompatible-Reactive block, Modular `1 Anchor × 1 Reactive + 0..N Pinned` profiles); Headerless Sections & Rows Canvas + Unified Exercise Bottom Scrim + Foreground Monotonic Rest Timer (firing after every working set, never Warmups) + Rest-Timer-Aware Pause + Immediate Commit on Finish & Same-Day Same-Timezone Segment Append; Manual **Workout Template & Branch Builder** (`2–7` Templates/Branch) + Local Deterministic Planner; Unified Capacity Engine + Calibration + **Prediction Engine (Tiers 0–2 + Live Adjustment Layer)**; Workout History + Re-Accessible Debriefs + `commit --amend` / hard Delete (with strict XP/Level sync) + Retroactive Logging + FitNotes Dual-Format (`.fitnotes` SQLite Backup & CSV) Import Wizard; Manual Bodyweight tracking; Centralized `XP_ECONOMY` Config + Loot Chest (with Pending Lootbox recovery) + Quarterly Rewind; Unified Versioned Full-Data File Export & Import/Overwrite Restore via Android SAF file picker.
* **Should Have (v1.0):** Gemini AI Suite (API-key-only: Exercise Creator, Competing Online Workout Planner w/ refinement, AI Branch Architect); Nonagon Skill Graph + RuneScape Skill Badges + Stick Figure Mode; Custom Chart Builder + Auto-Mined Insights (`N ≥ 10`); Recurring Achievements.
* **Could Have (v1.0 Stretch):** Advanced Plate Calculator customizations.
* **Won't Have in v1.0 (Deferred to [v1.1 PRD.md](./v1.1%20PRD.md)):** COROS Pace 4 sync, Android Health Connect (`HeartRateRecord`/`WeightRecord`), Renpho smart scale auto-sync, Handedness sport attribution, automatic Google Drive cloud sync & Safe Merge, separate flat CSV export, Gemini OAuth/Google Sign-In, saved superset-group rest timers, multi-gym profiles, automated mesocycles, bodyweight goal lines, and body tape measurements.
