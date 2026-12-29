> [!WARNING]
> **HISTORICAL / ARCHIVED v1 SPEC — DO NOT USE AS CURRENT SOURCE OF TRUTH.**
> Superseded by live code and active docs: [CODEBASE_MAP.md](../CODEBASE_MAP.md) · [DECISIONS.md](../DECISIONS.md) · [UI_CONTRACTS.md](../UI_CONTRACTS.md) · [DESIGN_TOKENS.md](../../design-prototype/DESIGN_TOKENS.md).

# Git Good — XP Economy & Capacity Tuning Reference (`v1 XP_ECONOMY.md`)

> **Status:** v1.0 (MVP — Final)  
> **Companion to:** [v1 PRD.md](./v1%20PRD.md) · [v1 STRUCTURAL_UI_SPEC.md](./v1%20STRUCTURAL_UI_SPEC.md)  
> **Purpose:** Single source of truth for every tunable numeric constant governing Capacity, XP rewards, multipliers, decay curves, and leveling pace. The implementation MUST mirror this document in a single centralized config file so all values can be audited and tuned externally via the pure-JVM engines.

---

## 1. Capacity & Systemic Cost Constants

| Parameter | Default Value | Notes |
| :--- | :--- | :--- |
| Muscle Capacity EWMA time constant ($\tau_{\text{cap}}$) | `42 days` | Daily EWMA; displayed as weekly-equivalent rate (`× 7`) |
| Acute Muscle Load EWMA time constant ($\tau_{\text{acute}}$) | `7 days` | Daily EWMA; `Freshness = Capacity − Acute` |
| Minimum credit threshold for Session Muscle Baseline | `≥ 0.5` credit | Excludes trivial secondary splashes (`0.25`) from diluting per-session baselines |
| Neglect A:C ratio threshold (`Acute / Capacity`) | `< 0.50` (warning) · `< 0.25` (neglected) | Applied only when Muscle Capacity is above cold-start floor |
| Non-zero active Muscle Capacity threshold | `≥ 0.15` weekly-equivalent stimulus units | Replaces literal `> 0` (since EWMA asymptotically approaches 0) |
| Workout Template Completion threshold (normal) | `≥ 80%` expected Session Muscle Load | Checked per targeted Major Muscle Group in Workout Template |
| Workout Template Completion threshold (Deload mode) | `≥ 50%` expected Session Muscle Load | Aligned with Deload's reduced volume/load targets |
| Capacity High lookback window & min margin | Rolling `90 days` · `+5%` min margin | Capped at `1` Capacity High burst per muscle per session |
| Cold-start sufficiency threshold | `< 6` qualifying sessions crediting muscle `m` | Skipped when imported FitNotes history supplies `≥ 6` sessions |
| Cold-start ramp dampener | Linear blend `n / 6` on Capacity High XP | Prevents noisy early sessions from flooding XP |
| Layoff re-entry threshold | `≥ 42 days` without a qualifying commit | Resets acute fatigue and activates a 2-week gentle re-entry ramp |
| Default 9-Muscle Nonagon Target Shares ($T_m$) | Legs `18%`, Back `16%`, Chest `13%`, Shoulders `12%`, Cardio `12%`, Core `8%`, Triceps `8%`, Biceps `8%`, Forearms `5%` | Sums to `100%` (user-editable); Nonagon plots $N_m = \min((C_m / \sum C) / T_m,\; 2.0)$ |

### Default Exercise Systemic Cost Factors *(Gemini AI-Suggested Relative to Catalog; Editable per Exercise; Version-Triggering)*

| Movement Archetype | Systemic Cost Factor | Examples |
| :--- | :--- | :--- |
| Heavy Axial / Full-Body Compounds | `1.8 – 2.0` | Barbell Squat, Deadlift, Front Squat, Clean |
| Heavy Multi-Joint Upper / Hinge | `1.3 – 1.5` | Barbell Bench, Overhead Press, Weighted Pull-Up, Bent-Over Row, RDL |
| Machine / Dumbbell Compounds | `1.0 – 1.2` | Incline DB Press, Leg Press, Cable Row, Lat Pulldown |
| Mid-Size Isolations / Core | `0.7 – 0.8` | Bulgarian Split Squat (light), Hanging Leg Raise, Cable Fly |
| Small Isolations | `0.5 – 0.6` | Bicep Curl, Tricep Pushdown, Lateral Raise, Calf Raise, Forearm Curl |

### Single-Pass Session Workout Capacity XP Curve (`M_cap` — No Double-Scaling)
Let $r = \text{Session Systemic Load} / \text{Expected Systemic Baseline}$ (keyed per Workout Template, with global 42-day Systemic Capacity fallback). Applied **once** to `(Base Stimulus XP + Exercise Outcome Bonuses)` so Stimulus and Capacity never double-penalize the tails:

| Capacity Ratio $r$ | Scaling Rule | Behavior |
| :--- | :--- | :--- |
| $0 \le r < 0.50$ | Total multiplier `0.75` | Gentle sub-linear micro-session floor (2 micro-days still < 1 full session without harsh quadratic drop-off) |
| $0.50 \le r < 0.80$ | Linear interpolation `0.75 → 1.00` | Smooth ramp into full workout zone |
| $0.80 \le r \le 1.50$ | Total multiplier `1.00` | Full Workout Capacity zone (peak `1.0×` efficiency) |
| $r > 1.50$ | **Marginal-only taper** on work exceeding `1.50`: `0.50 × exp(−1.0 × (r − 1.50))` (floor `0.25`) | Sets up to `r = 1.50` keep `1.00×`; only excess stimulus above `1.50` tapers so total XP is always strictly monotonically increasing |

---

## 2. Prediction, Calibration & Sentiment Constants

| Parameter | Default Value | Notes |
| :--- | :--- | :--- |
| Fallback RIR (when exercise unrated) | `2.0 RIR` | Used for Stimulus calculation when no feedback is logged |
| Calibration EMA learning rate ($\alpha$) | `0.20` | Applied to $s_{e,m}$ and $k_e$ updates |
| Initial calibration clamp (first `5` sessions of exercise) | `±15%` per session | Allows fast recovery from bad initial priors |
| Steady-state calibration clamp (session `6+`) | `±5%` per session | Prevents single-day noise from drifting scale factors |
| Reference Exercise rolling window & hysteresis | `13 weeks` (91d) · `+2` sessions margin | Challenger must exceed incumbent by `≥ 2` qualifying sessions to trigger re-anchor |
| PR comparison epsilon tolerance | `0.5 lb` (`0.25 kg`) canonical | Prevents `lb ↔ kg` rounding from creating fake PRs |
| `0–10` Effort Slider mapping | `0` = `0%` overload / `3.0` target RIR · `5` = `+1.5%` / `1.5` RIR · `10` = `+4.0%` / `0.0` RIR | Piecewise linear across `0..10`; stored per session |
| Deload Mode automatic target scaling | `−40%` working sets · `−10%` Anchor load | Default duration `7 days` (user-configurable) |
| Overall Sentiment calibration weight | `0.25×` of per-exercise RIR weight | Modulates calibration & next-session expectation only (never historical Capacity) |

---

## 3. Level Curves & Pacing Targets

All tracks use infinite leveling (`L ≥ 1`, no max cap). Formula: $\text{XP\_to\_next}(L) = \text{round}(\text{Base} \times L^{\text{Exp}})$. Workout XP and Ledger entries are computed **once at Segment Finalization** (when Debrief closes intentionally or via Lazy Catch-Up after crash, on Retro Save, or during Batch Import—never at raw workout finish); unfinalized (`PENDING_DEBRIEF`) segments do not count toward Levels, Streak, or Weekly Close until finalized. Displayed Level MUST always stay strictly synchronized with total XP (including downward adjustments after `commit --amend` or hard Delete).

| Track | Formula (`Base`, `Exp`) | Target Pacing (Reference 4×/wk Lifter) |
| :--- | :--- | :--- |
| **Seasonal Muscle Level** *(resets Q1–Q4)* | `Base = 120`, `Exp = 1.20` | Reaches Lv. `8–12` per active muscle by end of a 13-week quarter |
| **Lifetime Muscle Level** *(permanent)* | `Base = 150`, `Exp = 1.38` | Reaches Lv. `12–16` in Year 1; Lv. `25–35` over 3–5 years |
| **Overall Athlete Level** *(Lifetime)* | `Base = 1200`, `Exp = 1.35` | Receives sum of all Muscle XP + Nominal XP; reaches Lv. `18–25` in Year 1 |
| **Overall Athlete Level** *(Seasonal)* | `Base = 900`, `Exp = 1.22` | Reaches Lv. `12–18` per quarter |

---

## 4. XP Reward Schedule & Buckets

### Bucket A — Workout Effort XP *(Credited to Per-Muscle XP + Overall Athlete XP)*

| Reward | Default Value | Trigger / Cap |
| :--- | :--- | :--- |
| Base Working Set Stimulus XP | `18 XP` per normalized Stimulus Unit (`S_ref ≈ 1.98`, where `8 reps @ ρ=0.80, RIR=2.0` = `1.00` unit) | Primary `1.0×` / Secondary `0.25–0.5×`; `Warmup` = `0 XP`. Passes once through `M_cap(r)` with Outcome Bonuses. |
| Exercise Success Bonus *(Stimulus-Scaled)* | `+20 XP × S_ex_norm` *(where `S_ex_norm = min(S_ex / 3.0, 1.5)`)* | Completed all planned working sets on the exercise without failing short; prevents farming via low-effort 1-set exercises. |
| Exercise Failure Bonus *(Stimulus-Scaled)* | **`+15 XP × S_ex_norm` (1st failed exercise)** → **`+10 XP × S_ex_norm` floor (subsequent failed exercises)** | At least `1` verified mechanical failure set (`[F]`) on that exercise (applies across all exercises); strictly lower than Exercise Success (`+20 × S_ex_norm`). |
| Progressive Overload / PR Crit | `+45 XP` | New PR (best Anchor at Reactive) or improved $A_1$; max `1` per exercise per commit (not scaled down by `M_cap`). |
| Capacity High Crit | `+45 XP` | New max Session Muscle Load over 90d lookback (`+5%` margin); max `1` per muscle per commit (not scaled down by `M_cap`). |

### Bucket B — Nominal, Consistency & Balance XP *(Credited to Overall Athlete XP Only)*

| Reward | Default Value | Trigger / Cap |
| :--- | :--- | :--- |
| Daily Commit Streak | `20 + 5 × effective_streak` (cap `70 XP`) | Personal rest grace from 42d cadence (`min 1`, `max 3` free rest days); exponential decay `× 0.65`/missed day beyond grace; hard reset on day `8+` consecutive missed days (`day 7` still decays) |
| Effort-Scaled Session Feedback | Max `32 XP × min(r, 1.0)` (`24 XP` exercise pool weighted by Stimulus share + `4 XP` sentiment + `4 XP` all-completed) | Prevents farming feedback XP by adding dozens of low-effort exercises |
| Multi-Muscle Session Bonus | `+20 XP` (2nd group) · `+40 XP` max (3rd group) | Each qualifying Primary group must reach `≥ 25%` of its expected Session Muscle Load; capped at 3 groups |
| Sequential Template Bonus | `+20 XP` | Workout Template completed in sequence within the same active Branch (**committing** a workout from a different Branch breaks the previous Cycle's sequence and switches the active Branch; merely activating a Branch does not) |
| Branch Completion Bonus | `+40 XP` (base) up to `+150 XP` | Scaled by actual Nonagon/muscle balance achieved across the completed Branch Cycle (all `2–7` Templates `≥ 80%` capacity) |
| Sequential Branch Bonus | `+50 XP` extra | Entire active Branch Cycle completed strictly in sequence (`sequence_intact = true`) |
| Non-Zero All-Muscles Bonus | `+35 XP` (weekly) | Awarded at week close (configured week-start day) if all 9 Major Groups maintain Muscle Capacity `≥ 0.15` |
| Sub-Region Balance Bonus | `+30 XP` (max `1×`/muscle/week) | Session reduces 42-day sub-region target-vs-actual L1 error by `≥ 2%` (hysteresis prevents oscillation farming) |
| Shake Off the Rust | `+35 XP` (max `1×`/muscle/14d) | Training a muscle whose Neglect A:C ratio was `< 0.25` to `≥ 50%` expected session load |
| High-Density Superset Efficiency | `+25 XP` | Commit uses `≥ 1` merged superset group AND Workout Density exceeds user's 42-day median by `≥ 10%` |
| Smart Improviser | `+15 XP` (max `1×`/commit) | Swapped exercise completed at `≥ 80%` of predicted target load |
| First Commit of the Week | `+40 XP` | First qualifying commit (`≥ 1` working set) after the configured week-start day |
| Bodyweight Check-In | `+20 XP` flat | Max `1×` per local calendar day (manual entry); credited immediately to Athlete XP and surfaced via non-blocking toast + Character ledger |
| Recurring / One-Off Achievements | `+25 XP` each | Repeatable milestones (e.g., every `500 mi` *"I'm Gonna Be"*, `100k lb` Quarter) + one-off badges |

---

## 5. Multiplier Stacking Rules

Multipliers apply **additively within their class, then multiplicatively** onto **Bucket A (Effort XP)** only (never compounding Bucket B nominal bonuses):

1. **Well-Rounded Multiplier (`+0.05` to `+0.15`, i.e., `1.05×–1.15×`):** Active when all 9 Major Groups exceed the Non-Zero Capacity threshold and the lowest-to-median Capacity ratio exceeds `0.40` (scaling linearly up to `1.15×` at `0.75`).
2. **Overload Momentum Multiplier (`+0.05`, i.e., `1.05×`):** Active when `≥ 2` consecutive qualifying commits earned at least one Overload or Capacity High Crit.
3. **Combined Cap:** `Max Multiplier = 1.20×` (`1 + WellRounded + OverloadMomentum`).

---

## 6. Reference-Session Tuning Audit *(Target: ~70–75% Effort Share)*

**Reference Session:** 2 primary muscle groups + 1 bonus group, 6 exercises (`S_ex = 3.0` → `S_ex_norm = 1.0` each; 4 Exercise Successes + 2 Exercises with Failure), 18 working sets (`18.0` primary + `3.5` secondary = `21.5` total muscle-credited Stimulus Units), `r = 1.0` (`M_cap = 1.0`), 2 Overload/Capacity Crits, 5-day streak, Sequential Template, Feedback complete, Sub-Region Balance hit:
* **Bucket A (Effort):** `21.5 × 18 (387 Base)` + `4 × 20 (80 Success)` + `15 + 10 (25 Failure)` × `1.0 (M_cap)` + `2 × 45 (90 Crits)` = **`582 XP`** (with `1.05×` multiplier = **`611 XP`**).
* **Bucket B (Nominal):** `45 (Streak)` + `32 (Feedback)` + `40 (Multi-Muscle)` + `20 (Seq Template)` + `30 (Sub-Region)` + `25 (Density)` = **`192 XP`**.
* **Effort Share:** `611 / (611 + 192)` = **`76.1%`** (**`3.18×`** Effort-to-Nominal; lands at **`~71%`** on First Commit of Week or Branch Completion days).
* **Anti-Farming Audit (12 × 1-set low-effort exercises, `S_set = 0.4` each, `r = 0.25`):** Base `86 XP` + Outcome `32 XP` × `0.75 (M_cap)` = **`89 XP`** Effort; Feedback `32 × 0.25` = **`8 XP`** — completely un-farmable.

---

## 7. Undefined Constants & Formulas Addendum *(Proposed Defaults — Pending Approval Before Phase 1)*

> **Status:** Proposed concrete defaults for all remaining unspecified knobs so parallel coding sub-agents never invent conflicting constants ad-hoc. Must be approved before Phase 1 starts and mirrored in `XpEconomyConfig`.

| # | Knob / Function | Proposed Default Value / Formula | Notes |
| :--- | :--- | :--- | :--- |
| 1 | **Intra-session fatigue attenuation $\phi(F)$** | $\phi(F) = \max(0.75,\; 1.0 - 0.025 \cdot F(m))$ | $F(m)$ = cumulative prior working `Set Stimulus` credited to muscle $m$ in active session (`1.00` fresh → `0.90` at `F=4` → floor `0.75` at `F≥10`). |
| 2 | **Daily EWMA smoothing factor $\alpha(\tau)$** | $\alpha(\tau) = 1 - e^{-1/\tau}$ | Exact continuous-decay form ($\alpha_{42} \approx 0.02353$, $\alpha_7 \approx 0.1331$); update $X_t = (1-\alpha)X_{t-1} + \alpha L_t$. |
| 3 | **Tier 0 $\rho$ fallback (no $A_{1,e}$)** | $\rho_{\text{fallback}} = 0.80$ | Matches standard set reference $\rho = 0.80$ so an `8-rep @ 2.0 RIR` Tier 0 working set produces `1.00` Stimulus Unit. |
| 4 | **Per-exercise RIR back-inference** | $\text{RIR}_i = \min(5.0,\; \text{RIR}_n + 0.5 \cdot (n - i))$ | Rated set $n$ maps `Easy=4.5`, `Mod=2.0`, `Hard=0.5`; earlier working sets $i < n$ step up `+0.5 RIR`/set (clamped `5.0`); any `[F]` set overrides to `0.0 RIR`. |
| 5 | **Age/Sex Population Reference Floors** | Neutral weekly floor: `3.0` (Large: Legs, Back, Chest, Shoulders, Cardio) · `1.5` (Small: Core, Triceps, Biceps, Forearms). Age factor: `1.00` (`<35`), linear `−0.008/yr` to age `75` (floor `0.68`). Sex factor: `1.00` (`Male`/`Unspecified`), `0.85` (`Female`). | Used strictly as Cold-Start priors and informational balance cues. |
| 6 | **Branch Completion balance scaling** | $\text{XP} = \text{round}(40 + 110 \cdot B_{\text{cycle}})$ where $B_{\text{cycle}} = \max(0,\; 1 - \frac{1}{2}\sum_{m} |P_m - T_m|)$ | $P_m$ = actual cycle stimulus share, $T_m$ = target share (excluding Injury-flagged muscles); smoothly spans `+40 XP` to `+150 XP`. |
| 7 | **Exact `effective_streak` under decay** | Stored as `Double` (`effective_streak_raw`): `+1.0` per qualifying commit day; `×0.65` per missed non-frozen day past free-rest grace (`1..3d`); hard reset `= 0.0` on `8` consecutive missed days. | Streak XP uses `min(70, round(20 + 5 * effective_streak_raw))`; UI displays `floor(effective_streak_raw)` (min `1` when `>0`). |
| 8 | **Layoff 14-day gentle re-entry ramp** | Days $d \in [1, 14]$ from first return commit: Capacity High XP dampened by $d/14$; Tier 1 Anchor target scaled by $0.85 + 0.15 \cdot (d - 1)/13$. | Linear recovery from `−15%` Anchor on Day 1 to `0%` on Day 14 while suppressing false Capacity High floods. |
| 9 | **Quick-Add Pill rep/load schemes** | `Warmup`: `1×8 @ 50%` (`[W]`). `Warmup Ramp`: `50%×8, 65%×5, 80%×3` (`[W]`, or 2 sets `55%×8, 75%×4` if Anchor `<40 kg`). `Strength`: `1×5 @ A(5)`. `Endurance`: `1×15 @ A(15)`. `Last Set`: exact clone of prior working set. | Percentages apply to predicted Set 1 working Anchor (rounded to station `increment_step`). |
| 10 | **Concrete v1 Achievement catalog (`+25 XP`, SI)** | **One-Off:** `First Commit` (`1`), `First PR` (`1`), `First Branch Cycle` (`1`), `Well-Rounded Debut` (1st all-9 weekly close), `Superset Strategist` (1st Density bonus), `First Bodyweight Log` (`1`). **Recurring:** `"I'm Gonna Be"` (every `804,672 m` = `500 mi`/`800 km`), `Heavy Hauler` (every `45,359 kg` = `100k lb`/`45k kg` quarterly tonnage), `Century Club` (every `100` commits), `PR Hunter` (every `25` PRs), `Cycle Master` (every `5` cycles). | All thresholds evaluated in canonical SI; display labels localize on unit toggle without double-awarding. |
| 11 | **Sub-Region Balance hysteresis** | Requires $\text{L1}_{\text{after}} \le \text{L1}_{\text{before}} - 0.02$ AND $\text{L1}_{\text{after}} < \text{L1}_{\text{watermark}}$ (watermark resets only after `≥7d` and `≥+0.05` upward drift). | Prevents oscillating between sub-regions week-to-week to farm `+30 XP`. |
| 12 | **Crit caps under same-day aggregation** | Capped **per `local_date` (per day)**: max `1` PR Crit per exercise per day, max `1` Capacity High Crit per muscle per day. | Preserves Per-Day Aggregation invariance so splitting a workout into two same-day segments never doubles Crits. |
| 13 | **Per-muscle Bucket A XP allocation** | Working-set Base XP credits each muscle $m$ by $w_{e,m}$. Exercise Outcome Bonus & PR Crit split across exercise $e$'s credited muscles by normalized share $w_{e,m} / \sum_j w_{e,j}$. Capacity High Crit credits `100%` to triggering muscle $m$. `M_cap(r)` and Multipliers (`≤1.20×`) scale each muscle's eligible Bucket A XP identically; Overall Athlete Bucket A XP = exact sum of all 9 muscles' Bucket A XP. | Conserves total XP across single- and multi-muscle exercises with zero Athlete/Muscle ledger drift. |
