> [!WARNING]
> **HISTORICAL / ARCHIVED v1 SPEC — DO NOT USE AS CURRENT SOURCE OF TRUTH.**
> Superseded by live code and active docs: [CODEBASE_MAP.md](../CODEBASE_MAP.md) · [DECISIONS.md](../DECISIONS.md) · [UI_CONTRACTS.md](../UI_CONTRACTS.md) · [DESIGN_TOKENS.md](../../design-prototype/DESIGN_TOKENS.md).

# Git Good — Tier-1 UI Design & UX Handoff (`v1 UI_DESIGN_HANDOFF.md`)

> **Status:** Authoritative implementation bridge from `design-prototype/` into Jetpack Compose  
> **Scope:** Obsidian Forge visual system (`:core:ui-common`) + Tier-1 Core Loop (**Views 1–8, 10–12**) + minimal `:core:*` UX deltas. Secondary views (**Views 13–30**) remain structural until the core gym loop is dogfooded.  
> **Companion Sources:** [DESIGN_TOKENS.md](../design-prototype/DESIGN_TOKENS.md) · [index.html](../design-prototype/index.html) · [v1 VISUAL_DESIGN.md](./v1%20VISUAL_DESIGN.md) · [v1 INTERACTION_SPEC.md](./v1%20INTERACTION_SPEC.md) · [AGENTS.md](../AGENTS.md)

---

## 1. Guiding Principles for Implementors

1. **Structural Foundation Already Exists:** Phases 0–5 (Room, pure-JVM engines, domain use cases, 30 structural Compose screens, Hilt DI, `AppNavHost`) are already built. Enhance existing `*Screen`/`*Components`/`*UiMapper` files cleanly rather than rewriting business math or breaking `Modifier.testTag`s unnecessarily.
2. **UX Clarity Over Animation Jank:** Use clean, idiomatic Jetpack Compose transitions (`AnimatedVisibility`, `animateContentSize`, `animateFloatAsState`, `animateColorAsState`). Do **not** over-engineer fragile particle systems or custom shaders from the HTML mock (e.g., Wormhole Rift banner or 3D Lootbox vault can be clean, crisp Compose cards/overlays with subtle elevation & progress animations).
3. **Never Read All of `design-prototype/index.html`:** It is ~12,200 lines. Read **only** the specific component line range for your assigned view in §4 below.
4. **Strict `AGENTS.md` Rules:** Keep `.kt` files under `~250–300` lines, zero `android.*` in pure-JVM modules, zero sibling `:feature:*` imports, and preserve `⋮` accessibility fallbacks alongside swipe/hold gestures.

---

## 2. Shared Design System & Building Blocks (`:core:ui-common`)

All Obsidian Forge theme primitives and cross-feature widgets live in `core/ui-common/src/main/kotlin/me/fru1t/gitgood/core/ui/` so `:feature:today`, `:feature:workout`, and `:feature:debrief` share one consistent visual language.

### 2.1 Theme & Tokens (`theme/`)
Mirror every value from [DESIGN_TOKENS.md](../design-prototype/DESIGN_TOKENS.md):
- **`GitGoodColors` (`CompositionLocal`):**
  - Surfaces: `canvas (#0B0E14)`, `card (#121721)`, `elevated (#1A2130)`, `interactive (#222B3E)`, `completed (#0E131B)`, `scrim (rgba 5,8,13,0.74)`, `border (#232C3D)`, `borderStrong (#334158)`.
  - Ink: `primary (#F1F5F9)`, `secondary (#94A3B8)`, `muted (#64748B)`, `inverse (#090D14)`.
  - Accents: `commit (#22C55E / hi #4ADE80)`, `xp (#38BDF8 / hi #7DD3FC)`, `legendary (#F59E0B / hi #FBBF24)`, `cardio (#FB7185)`, `resume (#F97316)`.
  - Attributes: `warmup (#60A5FA)`, `dropset (#F59E0B)`, `failure (#C084FC)` *(intentionally non-red)*, `modifier (#2DD4BF)`, `destructive (#EF4444)`, `roughDay (#171E2E / #818CF8)`.
  - Recovery / Commit status: `deload (#38BDF8)`, `injury (#F59E0B)`, `vacation (#A78BFA)`, `layoff (#64748B)`, `commitEmpty (#161C28)`.
- **`GitGoodTypography`:** Display/title (`Space Grotesk` or clean geometric sans fallback), body (`Inter` / default sans), **all numbers/timers/weights/reps/tags** in monospace with `fontFeatureSettings = "tnum"` (tabular numerals).
- **`GitGoodTheme`:** Dark-only Material 3 `darkColorScheme` wired in `:app`'s `MainActivity.kt` around `AppNavHost`.
- **`ReadinessStyle.from(readinessPct, isNeglected)`:** Smooth dark-mode readiness interpolation: `100–75%` Fresh (`#38BDF8`), `74–45%` Recovering (`#6366F1`), `44–20%` Fatigued (`#EC4899`), `19–0%` Gone (`#EF4444`), Neglected (`#131720` fill / `#334155` stroke / `#64748B` ink).

### 2.2 Reusable Building Blocks (`components/`)
| Composable | Reused By | Purpose & Behavior |
| :--- | :--- | :--- |
| `ObsidianCard` | All views | Rounded `14–20dp` card (`surface.card` + `1dp` `border.subtle`, optional accent border). |
| `MuscleIcon` | Today, Picker, Workout, Debrief | Compact vector/Canvas glyph for each of the 9 canonical `MajorMuscleGroup`s. |
| `NonagonRadar` | Today (mini + expanded), Debrief (before/after) | 9-axis polygon radar plotting $N_m$ vs. dashed `1.0×` target ring; supports mini preview (`34dp`) and interactive full size (`~200dp`). |
| `SkillBadge` | Today HUD, Debrief Body | Compact muscle card showing `MuscleIcon`, bold Seasonal Lv + muted `/Lifetime` sub-number, muscle name, and bottom readiness/XP bar. |
| `CardioHpBar` | Today Hero corner | RPG HP/Stamina bar (`♥ HP Lv.X`, `%`, segmented fill gauge); supports compact corner mode. |
| `MuscleSetChips` | View 3 (Rotations, Workouts, Vibes) | Row of mini muscle badges paired with `×N` set counts. |
| `CompactEffortStrip` | View 5 (`Draft` top bar) & View 6 (Footer Drawer) | `Session Effort (0–10)` slider with plain-English intensity label (`Recovery`/`Steady`/`Hard Push`/`All-Out`), `+X.X% · ~Y RIR`, 1-tap **`Sets: 3` ↔ `Sets: Auto`** pill, and conditional **`↺ Auto`** reset pill (visible only when manual pins exist). |
| `MuscleSlotCard` | View 5 (Draft & Active), future View 14 | Dashed sky-border card (`✦ Chest Slot`, target set count + suggested exercise) with `Pick Exercise`, `✦ Auto-Fill`, and `✕` drop actions. |
| `AddExerciseMuscleCard` | View 5 bottom (Draft & Active) | Single unified `"Add Exercise"` card containing tappable muscle chips directly inside it + search/all-exercises action (replaces separate `+ Add Exercise` / `+ Muscle Slot` buttons). |
| `HoldFillButton` | View 5 `[6]` box, View 7 `Hold to Log` | Press-and-hold (`~180–250ms` for `[6]`, `~400ms` for sheet confirm) fill-progress button that distinguishes short tap from intentional hold. |

---

## 3. Minimal Domain & Contract UX Deltas (`:core:model`, `:core:contracts`, `:core:domain`, `:core:testing`)

These small additions enable the finalized View 3 → View 5 unified planning/lifting workflow without breaking existing engine math or Room schema invariants:

1. **Implicit Field-Level Pinning ("Touch = Pinned", Zero Lock Icons):**
   - On `DraftSet` (`:core:model` + Room entity/converter if persisted, defaulting to `false`): add `isAnchorPinned: Boolean = false`, `isReactivePinned: Boolean = false`, plus `basePlannedAnchor: Double?` / `basePlannedReactive: Int?` (optional baseline for clean slider re-evaluation).
   - Add `MutateDraftUseCase.savePlannedSetTarget(setId, anchor?, reactive?, left?, right?, pinAnchor, pinReactive)` and `MutateDraftUseCase.resetManualPins()`.
   - When `MutateDraftUseCase.setEffortSlider(value0to10)` runs on uncompleted working sets:
     - Respect `isAnchorPinned` and `isReactivePinned` (never overwrite pinned values).
     - **Cross-metric intelligence:** If `isAnchorPinned && !isReactivePinned`, hold Anchor fixed and adjust Reactive along the $A(R)$ effort delta; if `!isAnchorPinned && isReactivePinned`, hold Reactive fixed and adjust Anchor; if both pinned, leave row untouched.
2. **Default Working Sets (`Sets: 3` ↔ `Sets: Auto`):**
   - Default to **3 working sets** (`DraftSetCountMode.FIXED_3` vs `AUTO`) on `Draft` (and optionally `UserPreferences.defaultWorkingSets = 3`).
   - On `FIXED_3`: newly added/auto-filled exercises seed `3` working sets and Effort slider scales Anchor/Reactive only (manually adding a 4th set on one exercise keeps that exercise at 4 sets).
   - On `AUTO`: Effort slider / Prediction Engine may also scale set counts on exercises whose set count wasn't manually edited.
3. **Draft-Level Muscle Slots & Launch From Muscles:**
   - Support unresolved `DraftMuscleSlot(id, majorMuscleId, targetWorkingSets)` on `DraftAggregate` so Muscle Slots survive from View 3 (`Pick Muscles` or Template slots) directly into View 5 and can also be added/dropped/resolved mid-workout.
   - Add `LaunchSource.FromMuscles(muscleIds: List<MuscleId>)` to `StartDraftUseCase` (stages a `Draft` with those `DraftMuscleSlot`s and 0 completed sets).
   - Add `MutateDraftUseCase`: `addMuscleSlot(muscleId)`, `removeMuscleSlot(slotId)`, `fillMuscleSlot(slotId, exerciseId?)` (`null` = neglect/freshness auto-fill).

---

## 4. Screen-by-Screen Blueprint & Prototype Line Pointers

> Line numbers refer to [design-prototype/index.html](../design-prototype/index.html).

### Group A — `:feature:today` (Views 1–4)

| View | Existing Package | Prototype Lines | Finalized UX & Visual Spec |
| :--- | :--- | :--- | :--- |
| **View 1: Today Hub** | `feature/today/hub/` | `TodayHubView` L6351<br>`FuturisticCharacterHud` L3907<br>`NonagonRadar` L1332<br>`CardioHpBar` L4394 | • Bleed-through floating top-right controls (outline `⚙` + 4-state CTA: scroll-squishing green `Start` when Idle; non-collapsing orange `Resume + timer` when Workout; sky `Fast-Forward` when paused stale; gold `Debrief` when pending lootbox).<br>• Scrolling spoke pills (`Branches & Templates`, `Exercise Library`).<br>• **Unified Character Card:** Bodyweight quick-log corner + `CardioHpBar` corner; floating `Muscle Balance` card (expands `NonagonRadar` inline); body/stick figure flanked by 6 `SkillBadge`s (tap expands inline sub-region stats); clickable Season + Lifetime Athlete XP strip.<br>• **Today Split Card:** Active Rotation next template (`Launch →`) + aligned Data Lab featured exercise goal preview.<br>• **Training Commits Graph:** Horizontally scrollable single-status grid (`Commit` `#22C55E`, `Deload`, `Injury`, `Vacation`, `None`) with Season rewind links. |
| **View 2: Fast-Forward / Stale Draft** | `feature/today/stale/` | `FastForwardView` L1876 | • Clean header (`← Fast-Forward`), Draft snapshot card (template, start time, halted timer, itemized Logged vs. Unfinished counts).<br>• Resolution actions with clear hierarchy: Primary `Start a new workout (drop)` (commit logged, drop unfinished → Debrief), `Save for next workout (stash)` (commit logged, carry remainder), `Continue this workout (rebase)` (disabled/struck-through past stale cutoff), and 2-step `Discard`. Map cleanly to existing `StaleAction`s. |
| **View 3: Start Workout** | `feature/today/picker/` | `TemplatePickerView` L2191 | • **1-Step Read-Only Launcher** (zero Step 2 "Goals" editor—every pick drops straight into View 5 `Draft`).<br>• Header: `← Start Workout`, Recovery badges (`Deload`/`Guard`), `⧉ Copy Past` trigger.<br>• 3-Mode Deck: **`Rotations`** (Active expanded on top w/ `Today`/`Done`/`Skipped` pills → `All Rotations` divider → `New rotation +` → collapsed inactive rotations), **`Workouts`** (Search + `+` create, multi-select AND muscle pills + collapsible Sort/Sets filter drawer, unified cards w/ Rotation takeover vs 1-off sheet), **`Vibes`** (**Card 1: Pick Muscles** multi-select → `Stage N Muscle Slots` or `Start Blank Slate`, **Card 2: Data Labs Best Fit**, **Card 3: AI / Local Plan** prompt box). |
| **View 4: Quick Bodyweight** | `feature/today/bodyweight/` | `QuickBodyweightModal` L1518 | • Compact centered modal with decimal input, hanging `+20 XP!` pill when today's check-in is available, 4 sweaty-thumb steppers (`−1`, `−0.1`, `+0.1`, `+1`), and full-width `Save Bodyweight` CTA. |

### Group B — `:feature:workout` (Views 5–8, 10–11)

| View | Existing Package | Prototype Lines | Finalized UX & Visual Spec |
| :--- | :--- | :--- | :--- |
| **View 5: Active Workout Canvas** | `feature/workout/canvas/` | `ActiveWorkoutView` L7231<br>`SetRow` L4859 | • Headerless focus screen w/ subtle top eyebrow (`Draft · <Title>` + `Timer starts on Set 1` while 0 sets logged → `Active Workout · <Title>` once Set 1 completes).<br>• **Draft-Only Top `CompactEffortStrip`:** Visible when 0 sets completed; auto-collapses into View 6 Footer Drawer once Set 1 is logged.<br>• **Unified Completed Block** at top (compact dimmed rows, inline exercise name, auto-detected `Superset` pill on interleaved sets) + collapsible per-exercise Quick RIR strip (`Easy 4+` / `Med ~2` / `Hard 0–1`).<br>• **Grouped Planned Sections** below: clickable exercise header (`💤 Ns`, tap → View 8 Scrim; hold-drag to reorder) + `SetRow`s (`Current` ribbon on next set, PR anticipation glow, tiny amber dot on implicitly pinned weight/reps, `[W][D][F]` pills, right-edge `[6]` hold-to-complete / short-tap custom entry, swipe-left delete w/ 5s undo, `⋮` fallback).<br>• **Reusable `MuscleSlotCard`s** (same before Set 1 and mid-workout).<br>• **Bottom `AddExerciseMuscleCard`:** Single `"Add Exercise"` card with tappable muscle chips inside (tapping a muscle stages a slot or opens View 10 filtered to that muscle) + search/all trigger. |
| **View 6: Floating Footer & Drawer** | `feature/workout/footer/` | `PinnedFloatingFooter` L5410 | • Pinned floating pill (`Elapsed` · `Rest/Stopwatch` · `Progress`), reversible `DONE!` squish CTA when all sets complete, and `↑ Jump to current set` pill.<br>• Expanded Drawer contains: **`CompactEffortStrip`** (`Session Effort 0–10`, `Sets: 3 / Auto`, conditional `↺ Auto`), Rest/Stopwatch controls (`−30s`/`+30s`/`Skip`), `Pause & Hub`, `Finish Early`, and 2-step `Discard Workout`. |
| **View 7: Inline Entry & Attributes** | `feature/workout/entry/` | `CustomEntryModal` L4611 | • Bottom sheet with Exercise + Set #, flanked Load steppers, flanked Reps (or L/R) steppers + quick rep presets, auto-`[F]` shortfall indicator.<br>• Dual bottom actions for incomplete sets: **`Save Target`** (updates planned target & implicitly pins touched field(s) without completing) + **`Hold to Log`** (completes set).<br>• Attributes bottom sheet explaining `[W]`, `[D]`, `[F]`, `RP`, `FIN`. |
| **View 8: Exercise Bottom Scrim** | `feature/workout/scrim/` | `ExerciseBottomScrim` L5726 | • Isolated exercise header + slide-up sheet: 2-column setup table (Rest `−30s/−5s/val/+5s/+30s`, Station sheet trigger, wrapping Setup notes), consolidated Completed & Incomplete sets, Quick-Add pills + Manual Target with live `% overload` (or `∞`), and tabbed context (`Curve` `1–30r`, `History` tap-to-copy, `PR Table`, `Versions`). |
| **Views 10–11: Selector & Smart Swap** | `feature/workout/selector/`<br>`feature/workout/swap/` | *(Apply Obsidian Forge tokens)* | • Style existing Two-Path Discovery (`View 10`) and Smart Swap (`View 11`) with `GitGoodTheme`, `ObsidianCard`, and match badges when opened from a `MuscleSlotCard`. |

### Group C — `:feature:debrief` (View 12)

| View | Existing Package | Prototype Lines | Finalized UX & Visual Spec |
| :--- | :--- | :--- | :--- |
| **View 12: Post-Workout Debrief** | `feature/debrief/` | `PostWorkoutDebriefView` L8582 | • **Phase A (`PENDING_DEBRIEF`):** Saved raw receipt + cheeky Data Lab fact, unified `Effort` card (full-width per-exercise RIR pills + 5-tier `Rough → Dialed` sentiment), `Update template` checkbox with git-style diff preview (`+`/`~`/`−`), and `Finalize & Open XP Loot Chest →` CTA.<br>• **Phase B (`FINALIZED`):** `Body` section (Before/After `NonagonRadar` + trained muscle `SkillBadge` XP gains & sub-region shifts), **XP Loot Chest** card (clean Compose hold/tap reveal → itemized XP cards + Season/Lifetime XP bar animations), **Prediction Engine** card (before/after curve + tappable calibration diff explanation modal), **Muscle Stamina Used** card (pre-workout ghost bar + indented sub-region bars), and `Done · Return to Today Hub`. |

---

## 5. Swarm Execution Boundaries & Verification Gate

Keep concurrent workers strictly disjoint:
- **Stage 1 (Parallel Foundation):**
  - `ui-system`: `core/ui-common/**`
  - `core-deltas`: `core/model/**`, `core/contracts/**`, `core/domain/**`, `core/testing/**`, `core/database/**` *(minimal Draft columns/converters only if needed)*
- **Stage 2 (Parallel Vertical UI Slices — after Stage 1):**
  - `today-ui`: `feature/today/**`
  - `workout-ui`: `feature/workout/**`
  - `debrief-ui`: `feature/debrief/**`
- **Stage 3 (Wiring & Verification):**
  - Wire `GitGoodTheme` in `app/src/main/java/me/fru1t/gitgood/MainActivity.kt` (keep dark status/nav bar icons legible with `safeDrawingPadding`).
  - Run on Windows PowerShell:
    ```powershell
    .\gradlew.bat :checkModuleBoundaries
    .\gradlew.bat :core:model:test :core:contracts:test :core:domain:test :core:ui-common:testDebugUnitTest :feature:today:testDebugUnitTest :feature:workout:testDebugUnitTest :feature:debrief:testDebugUnitTest
    .\gradlew.bat :app:assembleDebug
    ```
