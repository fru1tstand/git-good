# Git Good — Living UI & Interaction Contracts (`docs/UI_CONTRACTS.md`)

> **Living SSoT** for cross-screen UI invariants, accessibility contracts, and screen-group UX rules. Update alongside UI changes per `maintain-codebase-map`.
> **Tokens & Theme:** [DESIGN_TOKENS.md](../design-prototype/DESIGN_TOKENS.md) · `core/ui-common/src/main/kotlin/me/fru1t/gitgood/core/ui/theme/` · **ADRs:** [DECISIONS.md](DECISIONS.md) · **Screen Map:** [CODEBASE_MAP.md](CODEBASE_MAP.md)

---

## 1. Global Design System & Breakpoints

- **Obsidian Forge Tokens:** Dark-mode-first surfaces (`canvas #0B0E14`, `card #121721`, `elevated #1A2130`, `interactive #222B3E`, `completed #0E131B`); never use pure `#000000`.
- **Tabular Numerals:** Enforce `mono*` (`fontFeatureSettings = "tnum"`) on all weights, reps, timers, levels, XP counters, and `[W][D][F]` badges.
- **Touch Targets & Gym Ergonomics:** Achieved-value completion boxes `>= 48x44dp`; interactive filter/attribute pills `>= 40dp` hit zone; primary CTAs & floating footer `48–56dp` height.
- **Responsive Breakpoints:** Z Fold folded `<= 360dp` (`344dp` preview, `12dp` horizontal padding); standard phone `361–579dp` (`390dp` preview, `16dp` padding); Z Fold unfolded `>= 580dp` (`674dp` preview, `20dp` padding, adaptive 2-column grid).
- **Red-Accent Rule:** Reserve `colors.destructive` (`#EF4444`) strictly for irreversible destructive actions (`Delete Set`, `Discard Workout`, `Delete Commit`). Never use harsh red for `[F]` failure tags (`#C084FC`) or rough-day diffs (`roughDay`); the sole red UI-feedback exception is the View 5/6 `CompactEffortStrip` Effort=10 `"To Failure"` intensity band & summary readout (ADR-016).

---

## 2. Accessibility & Gesture Contracts

- **Default `⋮` Overflow Fallback (ADR-014):** On all standard screens and History tabs, every swipe or press-and-hold row action MUST also be reachable via a visible `⋮` overflow menu (`RowOverflowFallbackMenu`) to prevent Android edge-back gesture traps.
- **Gesture-First Exceptions — Views 5 & 8 (ADR-016 & ADR-017):** View 5 (`ActiveWorkout`) and View 8 (`ExerciseScrim` today-set rows) omit visible `⋮` overflow menus to preserve high-density gym ergonomics and match `design-prototype/index.html`, and MUST retain full TalkBack `semantics { customActions }` parity on headers and set rows.
- **Testing & Bounds Hygiene:** Attach stable `Modifier.testTag("<feature>_<element>")` to interactive controls, state containers, and error banners; verify modals/sheets/drawers at `344dp` folded width (plus IME insets when text inputs are present).
- **Vector Iconography & Semantic Scrims (ADR-019):** Production UI uses `:core:ui-common` `ic_gg_*.xml` VectorDrawables via `GitGoodIconType` (zero pictorial emojis or raw `"✕"` literals). All `ModalScrimScaffold` sheets declare `ScrimDismissBehavior` (`SAVE` -> `"Swipe down to save"`, `CANCEL` -> `"Swipe down to cancel"`, `CLOSE` -> `"Swipe down to close"`).
- **Fixed Log-Share `NonagonRadar` (ADR-019):** All 4 `NonagonRadar` screens (`TodayHub`, `Debrief`, `ManualTemplateBuilder`, `ManualBranchBuilder`) plot raw `0%..100%` muscle capacity shares on a fixed logarithmic scale (`k = 50`, `22% -> 0.75 * R`) against the asymmetric `22%..5%` target polygon with measured zero-clip axis labels.

---

## 3. Screen-Group Contracts

### Group A — `:feature:today` (Views 1–4)

- **View 1 (`TodayHub`):** Hub-and-spoke layout with **zero bottom tabs**; bleed-through top-right outline settings icon + 4-state primary CTA (scroll-squishing green `Start` when idle, non-collapsing orange `Resume + timer` when active, sky `Fast-Forward` when stale, gold `Debrief` when pending lootbox). Unified Character Card pairs quick bodyweight corner (with shared parabolic `+20 XP` coin-physics absorption into `AthleteXpStrip` on check-in) + clamped `0–100%` `CardioHpBar` corner, inline-expandable log-share `NonagonRadar` (`Muscle Balance`), 6 flanking `SkillBadge`s, clickable Season/Lifetime XP strip, and wormhole `20%–80%` transition wipe.
- **View 2 (`StaleDraftModal`):** Clean `← Fast-Forward` header, halted-timer draft summary (logged vs unfinished counts), clear hierarchy (`Start a new workout (drop)` → Debrief, `Save for next workout (stash)`, disabled `Continue` past stale cutoff, 2-step `Discard`).
- **View 3 (`TemplatePicker`):** **1-step read-only launcher** (zero Step 2 goals editor; every pick launches straight into View 5 `Draft`). 3-mode `HoloDeckTabBar`: `Rotations` (active expanded on top with `Today`/`Done`/`Skipped` pills), `Workouts` (search, multi-select AND muscle pills, filter drawer), and `Vibes` (Pick Muscles → stage `DraftMuscleSlot`s, Data Labs Best Fit, AI/Local Plan).
- **View 4 (`QuickBodyweightModal`):** Centered decimal modal with overhanging `+20 XP!` sticker when today's check-in is available, 4 sweaty-thumb steppers (`−1`, `−0.1`, `+0.1`, `+1`), and full-width `Save Bodyweight` CTA.

### Group B — `:feature:workout` (Views 5–11)

- **View 5 (`ActiveWorkout`):** Headerless canvas with `Draft · <Title>` (`Timer starts on Set 1`) → `Active Workout · <Title>`; Draft-only top `CompactEffortStrip` (`0–10` discrete slider w/ Effort=10 `"To Failure"` red band, `Sets: 3 / Auto`, conditional `↺ Auto` reset) that collapses into View 6 once Set 1 completes. Unified completed block, stationary press-and-hold drag-to-reorder on collapsed sections & incomplete intra-exercise sets, swipe-left-only delete, auto-detected interleaved supersets, `LoadMode.UNILATERAL` auto-split, `MuscleSlotCard`s, unified `AddExerciseMuscleCard`, and auto-discard/auto-pause back flow (ADR-016).
- **View 6 (Footer & Drawer):** Pinned `PinnedWorkoutFooterBar` (`Elapsed` · `Rest/Stopwatch` · `Progress`, `DONE!` squish CTA, `↑ Jump to current set`); drawer houses `CompactEffortStrip`, timer controls (`−30s`/`+30s`/`Skip`), `Pause & Hub`, `Finish Early`, and 2-step `Discard Workout`.
- **View 7 (Modals):** `SetMetricEditorModal` (flanked load/reps steppers, implicit field-level `"Touch = Pinned"` via `Save Target` vs `Hold to Log`), `SetAttributesPopover` (`[W]`, `[D]`, `[F]`, `RP`, `FIN`), and `SetNoteModal`.
- **View 8 (`ExerciseScrim`):** Sheet header displays `"Swipe down to save"`, top-right `Replace` → `NavRoute.SmartSwap(defaultSameFamilyOnly = true)`, and `BackHandler` close-and-save flushing uncommitted setup notes & rest timer input. Today-set cards share View 5 parity (zero visible `⋮`, TalkBack `customActions`); History tab keeps `⋮` copy-to-today (ADR-017).
- **Views 9–11 (`StationPresetSheet`, `ExerciseSelector`, `SmartSwap`):** Hardware-only `StationPreset` rigging (`pulleyRatio`, `implementCount`, `baseWeightSi`, `stepsByUnit`) while `Exercise` owns `defaultLoadMode` + `bodyweightFraction` (ADR-018); `Muscle → ExerciseFamily → Variant` 1-step discovery with locked filter modes and `mm:ss` duration/pace numpad entry.

### Group C — `:feature:debrief` & `:feature:history` (Views 12, 21–24)

- **View 12 (`Debrief`):** Strictly **single-use** Post-Workout Debrief & Lootbox (no `HISTORY_REPLAY` per ADR-017). Phase A (`PENDING_DEBRIEF`) captures per-exercise RIR + 5-tier sentiment + `Update template` git-style diff preview before atomic `FinalizeSegmentUseCase`; Phase B (`FINALIZED`) reveals before/after `NonagonRadar`, `SkillBadge` XP gains, Loot Chest, Prediction calibration diff, and Muscle Stamina Used.
- **Views 21–24 (`WorkoutHistory`, `CommitDetail`, `RetroactiveLogger`, `FitNotesImportWizard`):** `CommitDetail` is the read-only post-reward overview with bottom-mounted `Amend Commit` & `Delete Commit` (ADR-017). History/Import respect immutable `local_date`, `countsTowardSeasonal` closed-season guards (ADR-012), `exercise_type_id`/counterweight FitNotes import, and auto-unhiding matched hidden catalog exercises (ADR-018).

### Group D — `:feature:branches`, `:feature:datalab`, `:feature:character`, `:feature:library` & `:feature:settings` (Views 13–20, 25–30)

- **Views 13–17 (`:feature:branches`):** `BranchesHub`, unified `ManualTemplateBuilder` (header-title tap opens settings drawer with select-all name input, marquee footer title; inline `ObsidianCard` exercise metadata controls with `Working sets`, `Warmup sets`, responsive `Min/Max` goal steppers falling back at `<= 320.dp` card inner width, 1-line `−15s / [s] / +15s` live-committed rest stepper + `Reset` pill, inline `CardioZone` chips, direct `✕` Remove + compact superset `⋮` menu, `MUSCLE_SLOT`-only `TemplateBuilderExerciseSheet` with no `"N sets"` pill or dashed placeholder set outlines on slots, drag-only reordering + TalkBack `customActions` without Move Up/Down buttons per ADR-020; plus 1-line aligned `CompactSubRegionBarRow` across Workout & Rotation balance tabs) / `ManualBranchBuilder` (supporting `FAMILY_SLOT` via `RESULT_SELECTED_FAMILY_SLOT` per ADR-018, 1-line aligned `CompactSubRegionBarRow`, and tap-outside focus/IME dismiss), `CompetingPlanner`, and `AiBranchArchitect` (20s OkHttp Gemini timeout with Local Deterministic fallback per ADR-009).
- **Views 18–20, 25 (`:feature:datalab`):** `DataLabOverview`, `MuscleDeepDive`, `CustomChartBuilder`, and `RecoveryWindowManager` (`Deload`, `Injury`, `Vacation`, `Layoff` bands). Plots `22%..5%` asymmetric target shares (`ABDUCTORS` `0%` bonus rule) and aerobic cardio curves (ADR-018/019).
- **Views 26–27 (`:feature:character`):** `CharacterSheet`, `SubRegionOverlay`, and `QuarterlyRewind` (`S{YYYY}Q{1-4}`).
- **Views 28–29 (`:feature:library`):** `ExerciseLibrary` & `ExerciseEditor` (`defaultLoadMode`, `bodyweightFraction`, 3-tier single-primary credits, structural versioning on exercises with commits per ADR-011/018).
- **View 30 (`:feature:settings`):** `Settings` (`SettingsUnits`, `SettingsAudio`, `SettingsProfile`, `SettingsData`, `SettingsGemini` `SettingsSection` deep links), unified SAF full-data JSON export/import, and Tink AEAD Keystore-encrypted Gemini API key (ADR-009/013).
