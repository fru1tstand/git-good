# Git Good — Codebase Map (`docs/CODEBASE_MAP.md`)

> Fast-navigation index for agents and humans. Check this first before grepping the repo.
> Root package: `me.fru1t.gitgood` · Active ADRs: [DECISIONS.md](DECISIONS.md) · UI contracts: [UI_CONTRACTS.md](UI_CONTRACTS.md) · Design tokens: [DESIGN_TOKENS.md](../design-prototype/DESIGN_TOKENS.md) · Iteration loop: [ITERATION_INFRA.md](ITERATION_INFRA.md)

## 1. Navigation Shell & Cross-Feature Contracts

- **NavHost assembly:** `app/src/main/java/me/fru1t/gitgood/nav/AppNavHost.kt` (wires all 9 feature `*NavGraph` extensions, `WormholeTransitionOverlay`, and `Modifier.debugDesignReviewRoot(currentRouteTag)`).
- **Typed routes:** `core/contracts/src/main/kotlin/me/fru1t/gitgood/core/contracts/nav/NavRoute.kt` (`@Serializable sealed interface NavRoute` + route enums).
- **Modal return keys:** `core/contracts/src/main/kotlin/me/fru1t/gitgood/core/contracts/nav/NavResultKeys.kt` (`SavedStateHandle` keys incl. `RESULT_SELECTED_FAMILY_SLOT` + `SelectedMuscleSlotResult`).
- **Start destination:** `NavRoute.TodayHub`.

## 2. Views 1–30 → Feature Modules, Routes & Files

Paths are relative to `feature/<mod>/src/main/kotlin/me/fru1t/gitgood/feature/<mod>/`. Each module owns `nav/FeatureNavGraph.kt` and `di/*FeatureModule.kt`.

| View | Title | `NavRoute` | Module | Key `*Screen.kt` / `*ViewModel.kt` (or Overlay) |
| ---: | :--- | :--- | :--- | :--- |
| 1 | Today Hub | `TodayHub` | `:feature:today` | `hub/TodayHubScreen.kt`, `hub/TodayHubViewModel.kt` |
| 2 | Stale Draft Modal | `StaleDraftModal` | `:feature:today` | `stale/StaleDraftScreen.kt`, `stale/StaleDraftViewModel.kt` |
| 3 | Template Picker | `TemplatePicker` | `:feature:today` | `picker/TemplatePickerScreen.kt`, `picker/TemplatePickerViewModel.kt` |
| 4 | Quick Bodyweight Modal | `QuickBodyweightModal` | `:feature:today` | `bodyweight/QuickBodyweightScreen.kt`, `bodyweight/QuickBodyweightViewModel.kt` |
| 5 | Active Workout Canvas | `ActiveWorkout` | `:feature:workout` | `canvas/ActiveWorkoutScreen.kt`, `canvas/ActiveWorkoutViewModel.kt` |
| 6 | Footer Drawer & Pause Dialog | *(overlay in View 5)* | `:feature:workout` | `footer/ActiveSessionFooterDrawer.kt`, `footer/PinnedWorkoutFooterBar.kt`, `footer/FooterDialogsAndPills.kt` |
| 7 | Set Entry & Attributes | *(overlay in View 5)* | `:feature:workout` | `entry/SetMetricEditorModal.kt`, `entry/SetAttributesAndNoteModals.kt` |
| 8 | Unified Exercise Bottom Scrim | *(in-screen sheet in View 5)* | `:feature:workout` | `scrim/ExerciseScrimScreen.kt`, `scrim/ExerciseScrimViewModel.kt` |
| 9 | Station Preset Picker & Manager | `StationPresetSheet` | `:feature:workout` | `station/StationPresetScreen.kt`, `station/StationPresetViewModel.kt` |
| 10 | Exercise Selector Sheet | `ExerciseSelector` | `:feature:workout` | `selector/ExerciseSelectorScreen.kt`, `selector/ExerciseSelectorViewModel.kt` |
| 11 | Smart Swap Flow | `SmartSwap` | `:feature:workout` | `swap/SmartSwapScreen.kt`, `swap/SmartSwapViewModel.kt` |
| 12 | Post-Workout Debrief & Lootbox | `Debrief` | `:feature:debrief` | `screen/DebriefScreen.kt`, `viewmodel/DebriefViewModel.kt` |
| 13 | Library (Rotations / Workouts / Exercises) | `Library` | `:feature:library` | `hub/LibraryScreen.kt`, `hub/LibraryHubViewModel.kt`, `list/LibraryExercisesTab.kt`, `list/ExerciseLibraryViewModel.kt` |
| 14 | Manual Template Builder | `ManualTemplateBuilder` | `:feature:branches` | `builder/TemplateBuilderScreen.kt`, `builder/TemplateBuilderViewModel.kt` |
| 15 | Manual Branch Builder | `ManualBranchBuilder` | `:feature:branches` | `builder/BranchBuilderScreen.kt`, `builder/BranchBuilderViewModel.kt` |
| 16 | Competing Workout Planner | `CompetingPlanner` | `:feature:branches` | `planner/SingleWorkoutPlannerScreen.kt`, `planner/SingleWorkoutPlannerViewModel.kt` |
| 17 | AI Rotation Architect | `AiBranchArchitect` | `:feature:branches` | `planner/AiBranchArchitectScreen.kt`, `planner/AiBranchArchitectViewModel.kt` |
| 18 | Data Lab Overview | `DataLabOverview` | `:feature:datalab` | `overview/DataLabOverviewScreen.kt`, `overview/DataLabOverviewViewModel.kt` |
| 19 | Muscle Group Deep-Dive | `MuscleDeepDive` | `:feature:datalab` | `deepdive/MuscleDeepDiveScreen.kt`, `deepdive/MuscleDeepDiveViewModel.kt` |
| 20 | Custom Chart Builder | `CustomChartBuilder` | `:feature:datalab` | `charts/CustomChartBuilderScreen.kt`, `charts/CustomChartBuilderViewModel.kt` |
| 21 | Workout History & Calendar | `WorkoutHistory` | `:feature:history` | `feed/WorkoutHistoryScreen.kt`, `feed/WorkoutHistoryViewModel.kt` |
| 22 | Commit Detail & Amend | `CommitDetail` | `:feature:history` | `detail/CommitDetailScreen.kt`, `detail/CommitDetailViewModel.kt` |
| 23 | Retroactive Workout Logger | `RetroactiveLogger` | `:feature:history` | `retro/RetroactiveLoggerScreen.kt`, `retro/RetroactiveLoggerViewModel.kt` |
| 24 | FitNotes Import Wizard | `FitNotesImportWizard` | `:feature:history` | `importwizard/FitNotesImportWizardScreen.kt`, `importwizard/FitNotesImportWizardViewModel.kt` |
| 25 | Recovery Window Manager | `RecoveryWindowManager` | `:feature:datalab` | `recovery/RecoveryWindowManagerScreen.kt`, `recovery/RecoveryWindowManagerViewModel.kt` |
| 26 | Character Sheet & Sub-Region | `CharacterSheet` / `SubRegionOverlay` | `:feature:character` | `sheet/CharacterSheetScreen.kt`, `sheet/CharacterSheetViewModel.kt`; `overlay/SubRegionOverlayScreen.kt`, `overlay/SubRegionOverlayViewModel.kt` |
| 27 | Quarterly Rewind | `QuarterlyRewind` | `:feature:character` | `rewind/QuarterlyRewindScreen.kt`, `rewind/QuarterlyRewindViewModel.kt` |
| 28 | Exercise Library *(tab inside View 13)* | `Library` | `:feature:library` | `list/LibraryExercisesTab.kt`, `list/ExerciseLibraryViewModel.kt` |
| 29 | Exercise Editor & AI Creator | `ExerciseEditor` | `:feature:library` | `editor/ExerciseEditorScreen.kt`, `editor/ExerciseEditorViewModel.kt` |
| 30 | Settings (Portability & API Key) | `Settings` | `:feature:settings` | `screen/SettingsScreen.kt`, `viewmodel/SettingsViewModel.kt` |

## 3. Core UseCases (`:core:contracts` → `:core:domain`)

Interfaces live under `core/contracts/src/main/kotlin/me/fru1t/gitgood/core/contracts/`; implementations live under `core/domain/src/main/kotlin/me/fru1t/gitgood/core/domain/` (pure JVM, zero `android.*`).

| Domain Area | Contract Interfaces (`core/contracts/.../`) | Implementations (`core/domain/.../`) |
| :--- | :--- | :--- |
| Today & Active Workout | `workout/`: `ObserveTodayHubUseCase`, `ObserveTemplatePickerUseCase`, `StartDraftUseCase`, `ResolveStaleDraftUseCase`, `ObserveActiveDraftUseCase`, `MutateDraftUseCase`, `CompleteSetUseCase`, `ObserveExerciseScrimUseCase`, `ApplySwapUseCase`, `FinishWorkoutUseCase` | `analytics/ObserveTodayHubUseCaseImpl.kt`, `finalization/ObserveTemplatePickerUseCaseImpl.kt`, `finalization/FinishWorkoutUseCaseImpl.kt`, `workout/*UseCaseImpl.kt` |
| Debrief & Lootbox | `debrief/DebriefUseCases.kt` (+ `DebriefPredictionCurveModels.kt`): `ObserveDebriefUseCase`, `SaveDebriefInputUseCase`, `FinalizeSegmentUseCase`, `MarkLootboxOpenedUseCase` | `finalization/ObserveDebriefUseCaseImpl.kt` (+ `DebriefPredictionCurveBuilder.kt`), `finalization/DebriefInputUseCaseImpls.kt`, `finalization/FinalizeSegmentUseCaseImpl.kt` |
| Branches & Planning | `branches/`: `ObserveBranchesHubUseCase`, `ManageBranchCycleUseCase`, `PlanWorkoutUseCase` | `finalization/ObserveBranchesHubUseCaseImpl.kt`, `finalization/ManageBranchCycleUseCaseImpl.kt`, `finalization/PlanWorkoutUseCaseImpl.kt` |
| Analytics & Catch-Up | `datalab/`: `RunLazyCatchUpUseCase`, `RecomputeDerivedCacheUseCase`, `ObserveDataLabUseCase`, `ManageRecoveryUseCase`; `character/`: `ObserveCharacterUseCase` | `analytics/`: `RunLazyCatchUpUseCaseImpl.kt`, `RecomputeDerivedCacheUseCaseImpl.kt`, `ObserveDataLabUseCaseImpl.kt`, `ManageRecoveryUseCaseImpl.kt`, `ObserveCharacterUseCaseImpl.kt` |
| History & Import | `history/`: `AmendCommitUseCase`, `DeleteCommitUseCase`, `LogRetroWorkoutUseCase`, `CopyCommitToDraftUseCase`, `ImportFitNotesUseCase`; `workout/`: `LogBodyweightUseCase` | `management/`: `AmendCommitUseCaseImpl.kt`, `DeleteCommitUseCaseImpl.kt`, `LogRetroWorkoutUseCaseImpl.kt`, `ImportFitNotesUseCaseImpl.kt`, `LogBodyweightUseCaseImpl.kt`; `workout/CopyCommitToDraftUseCaseImpl.kt` |
| Library & Portability | `library/ManageExerciseUseCase.kt`, `library/ManageStationPresetUseCase.kt`; `settings/PortabilityContracts.kt`: `ExportDataFileUseCase`, `ImportDataFileUseCase` | `management/`: `ManageExerciseUseCaseImpl.kt`, `ManageStationPresetUseCaseImpl.kt`, `ExportDataFileUseCaseImpl.kt`, `ImportDataFileUseCaseImpl.kt` |

Shared core models & utilities (`core/model/src/main/kotlin/me/fru1t/gitgood/core/model/`): `CatalogEnums.kt` (`SpeedDisplayUnit`, `StationEquipmentCategory`), `StationPresetSignature.kt` (`hardwareSignature()`, `LegacyStationPresetMigration`), `DefaultCatalogSchema.kt` (shared catalog/starter-plan JSON DTOs + `DefaultCatalogParser`), `ReactiveScaling.kt` (shared power-law block scaling across engines), `XpEconomyConfig.kt`. Contracts (`core/contracts/.../`): `common/CoroutinesAndClock.kt` (`ClockProvider`, `DispatcherProvider`, `TransactionRunner`), `common/AppResult.kt`, `settings/FullDataSnapshot.kt`.

## 4. Stateless Pure-JVM Engines (`:engine:*`)

| Module | Contract Interface | Entrypoint & Key Methods |
| :--- | :--- | :--- |
| `:engine:capacity` | `datalab/CapacityEngine.kt` | `engine/capacity/.../CapacityEngineImpl.kt` (+ `AerobicStimulusHelper.kt`, `BalanceAndFloorCalculator.kt`): `computeSetStimulus`, `computeSessionLoads`, `rollDailyEwmas`, `computeNonagon` (median-anchored), `computeSubRegionBalance` (0%-target bonus guard), `computeWorkoutDensity`, `computePopulationFloor` |
| `:engine:prediction` | `workout/PredictionEngine.kt` | `engine/prediction/.../PredictionEngineImpl.kt` (+ `SlotResolverHelpers.kt` for `MUSCLE_SLOT`/`FAMILY_SLOT`): `predictSetTargets`, `evaluateLiveAdjustment`, `computeGhostOverload`, `computeQuickAddSets`, `scoreSwapCandidates`, `generateLocalWorkoutPlan` |
| `:engine:calibration` | `datalab/CalibrationEngine.kt` | `engine/calibration/.../CalibrationEngineImpl.kt`: `inferSetRirs`, `selectReferenceAnchor`, `rescaleForReferenceChange`, `updateCalibration` |
| `:engine:xp` | `character/XpLedgerEngine.kt` | `engine/xp/.../ledger/XpLedgerEngineImpl.kt`: `computeDayAggregationDelta`, `computeWeeklyCloseBonus`, `computeLevelFromXp`, `rollDailyStreak`, `evaluateAchievements`, `buildQuarterlyRewindSnapshot` |

All tunable constants are centralized in **`core/model/src/main/kotlin/me/fru1t/gitgood/core/model/XpEconomyConfig.kt`** (see [DECISIONS.md](DECISIONS.md) ADR-007/017/018).

## 5. Persistence, Secrets & Infra Adapters

- **Room SQLite (`:core:database`):** `core/database/src/main/kotlin/me/fru1t/gitgood/core/database/db/GitGoodDatabase.kt` (`git_good.db`, v1 solo-dev zero-migration policy per ADR-018/024, `exportSchema = true`, 6 DAOs: `catalogDao`, `planningDao`, `draftDao`, `commitDao`, `progressionRecoveryDao`, `calibrationCacheDao`; catalog entities incl. `AppMetadataEntity` in `core/database/src/main/kotlin/me/fru1t/gitgood/core/database/entity/CatalogEntities.kt`).
  - Schema exports: `core/database/schemas/me.fru1t.gitgood.core.database.db.GitGoodDatabase/1.json`.
  - Store implementations: `core/database/src/main/kotlin/me/fru1t/gitgood/core/database/store/{analytics,history,planning}/`.
  - Bundled SSoT catalog & starter-plan JSONs: `core/database/src/main/assets/catalog/default_catalog.json` and `core/database/src/main/assets/catalog/default_starter_plans.json` (parsed via `DefaultCatalogSchema.kt`, seeded idempotently by `seedloader/CatalogSeedLoader.kt` with `AppMetadataEntity` guards).
- **Preferences DataStore & Tink AEAD (`:core:prefs`):**
  - `PreferencesStoreImpl.kt` (`gitgood_user_preferences`, non-secret `UserPreferences` + validation).
  - `CredentialStoreImpl.kt` (`gitgood_credentials`, Android Keystore master key `android-keystore://gitgood_credentials_master_key`, Tink `AES256_GCM` keyset in `gitgood_credentials_keyset_prefs`).
  - Hilt wiring: `core/prefs/src/main/kotlin/me/fru1t/gitgood/core/prefs/di/PrefsModule.kt`.
- **Infra adapters (`:infra:*`):** `:infra:fitnotes` (`.fitnotes` SQLite + CSV readers), `:infra:portability` (`FullDataSnapshot` JSON export/import + migrations), `:infra:gemini` (OkHttp unary JSON client, 20s timeout), `:infra:timer` (`WorkoutTimerForegroundService`).

## 6. Design System & Obsidian Forge Tokens

- **Canonical token spec:** `design-prototype/DESIGN_TOKENS.md` (interactive prototype: `design-prototype/index.html`; exact line-range index: `design-prototype/INDEX.md`).
- **Theme implementation (`:core:ui-common`):** `core/ui-common/src/main/kotlin/me/fru1t/gitgood/core/ui/theme/`
  - `GitGoodColors.kt` (`ObsidianForgeColors`, `LocalGitGoodColors`, semantic surfaces/inks/accents/superset/status/recovery colors).
  - `GitGoodTypography.kt` (`ObsidianForgeTypography`, tabular `mono*` styles with `fontFeatureSettings = "tnum"`).
  - `GitGoodTheme.kt` (`GitGoodTheme`, `GitGoodRadii`, `GitGoodSpacing`, `ObsidianDarkColorScheme`).
  - `ReadinessStyle.kt` (continuous `100%→0%` readiness gradient + neglected styling).
- **Shared primitives & formatters:** `core/ui-common/src/main/kotlin/me/fru1t/gitgood/core/ui/` (`StateHost`, `ObsidianCard`, `ObsidianActionButton`, `ModalScrimScaffold`, `NavSheetDialogHost`, `ScrimDragHandle`, `RowOverflowFallbackMenu` [`OverflowMenuTone`], `GitGoodTopHeader` [`enableTitleMarquee`], `UnitFormatters.kt`, `BodyweightAnchorFormatters.kt`, `CatalogLabelFormatters.kt`, `WorkoutDisplayFormatters.kt`, `NumpadValidator.kt` [`DURATION_MM_SS`/`PACE_MM_SS`/`ANCHOR_DECIMAL`], `HoldFillButton` [supports `onDisabledTap`], `SkillBadge`, `NonagonRadar`, `FloatingGeometricBackdrop`, `CompactSubRegionBarRow`, `CompactSubRegionDeltaBarRow`, `ContributionGraphSection`, `ContributionScrollableGrid`, `MuscleIcon`, `CardioHpBar`, `WormholeTransitionOverlay`, `FadingHorizontalChipRow` / `Modifier.horizontalEdgeFade` / `CompactFilterPillChip`, `CompactEffortStrip` [+ `CompactEffortStripParts.kt`], `ResponsiveStepperSize.kt`, `RirDisplayFormatters.kt`, `MuscleSetChips`, `DiagonalPrCornerPill`, `MuscleSlotCard`, `AddExerciseMuscleCard`, `WorkoutSetPrimitives`, `WorkoutSetMetricPair`, `PinnedThreeColumnFooterBar`, `HoloDeckTabBar` [supports `dense` & `enabled`], `SwipeRevealDeleteBox`, `PlannedSetCardShell`, `MathFormulaText` [true `BaselineShift` subscripts/superscripts], `ObsidianLineChart` [+ `ObsidianLineChartModels.kt`], `PredictionCurveChart` [+ `PredictionCurveChartModels.kt`], `GitGoodIcons` incl. equipment/hand/pulley/step/eye icons). Body silhouettes (`PlayerVisualMode`: `MALE`/`FEMALE`/`STICK`) live in `:feature:today` `common/SharedMuscleBodySilhouette.kt` + `common/SharedMuscleBodyDrawers.kt`, and `TodayHubSpokeNavSection.kt` top spoke pills are marked `INCOMPLETE` pending navigation rework.
- **Compose Previews:** `*Previews.kt` files inside `:core:ui-common`, `:feature:today` (+ `TemplatePickerPreviewFixtures.kt`), `:feature:workout`, `:feature:branches`, `:feature:library`, `:feature:history` (`WorkoutHistoryPreviews.kt`, `CommitDetailPreviews.kt`), `:feature:character` (`CharacterSheetPreviews.kt`), `:feature:debrief` (+ `DebriefPreviewFixtures.kt`), and `:feature:settings` wrapped in `GitGoodTheme` at `344dp` (Z Fold folded), `390dp` (phone), and `674dp` (Z Fold unfolded).

## 7. Simulation, Debug & Review Tooling

- **`:tools:sim` (pure-JVM FitNotes simulation CLI):** `tools/sim/` (fast `installDist` wrapper: `node tools/scripts/sim.mjs ...`) — loads `default_catalog.json` via `DefaultCatalogSchema.kt` and runs real `:core:domain` + `:engine:*` against `:core:testing` in-memory stores with `sqlite-jdbc`. Modes: `replay`, `trace`, `diff`, `export-snapshot`, `export-day`. Outputs live in gitignored `build/sim-reports/` only.
- **Debug review root & Time-Machine (`app/src/debug/`):**
  - `app/src/debug/java/me/fru1t/gitgood/nav/DebugDesignReviewModifier.kt` — exposes Compose `testTag` as Android `resource-id` and stamps `gg_route:<Route>` on the root node (no-op in release).
  - `app/src/debug/java/me/fru1t/gitgood/NavTestActivity.kt` — debug host activity for Compose nav tests.
  - `app/src/debug/java/me/fru1t/gitgood/debug/` *(Time-Machine & adb launch extras, release no-ops in `app/src/release/.../debug/`)* — persists pinned `debug_clock_date` in debug `SharedPreferences` across cold relaunches and handles `debug_route`, `debug_scenario` (`empty`, `mid_workout_pr`, `stale_draft`, `pending_debrief`), `debug_snapshot_path`, `debug_clock_date`, `debug_clock_clear`, `debug_workout_queue_path`, and `debug_workout_action` (`queue`, `stage`, `finish_finalized`).
- **Git Good Lab & Design Reviewer (`.agents/plugins/gitgood-lab/` + `tools/design-reviewer/`):** Workspace-bundled Antigravity MCP App plugin (auto-discovered at `.agents/plugins/gitgood-lab/` via portable `${PLUGIN_ROOT}/launch.mjs`, which auto-bootstraps `tools/design-reviewer/mcp-server.mjs` and single-file UI `dist/app.html` from `ui/*`) — uses `lib/*` services to drive ADB devices, run PII-safe FitNotes Time-Machine Day-T replays (`set_app_clock`, `apply_fitnotes_workout`, `load_fitnotes_day`), and dispatch `swarm-harder` feedback batches.
- **Cross-platform developer helper scripts (`tools/scripts/`):** `gradle.mjs` (lockfile-serialized Gradle + filtered output), `preview-snap.mjs` (Tier 1 headless Compose `@Preview` renderer sharing `build/logs/.gradle.lock`, emitting full absolute paths), `annotate-snap.mjs` (zero-dep pure-Node PNG callout/arrow/title annotator & max-5 side-by-side stitcher), `audit-hygiene.mjs` (line-cap / pure-JVM / static UI lint / PII / doc-drift / prototype-index / skill-budget check), `codebase-map-check.mjs` (shared `CODEBASE_MAP.md` drift checker), `sim.mjs` (`:tools:sim:installDist` runner), `adb-snap.mjs` (Z Fold display-aware ADB snap + `--disable-animations` / `--tap-tag` / `--dump-layout`), `doctor.mjs` (workstation preflight & `--fix` bootstrapper), `restart-mcp.mjs` (single whitelistable Antigravity MCP server hot-restarter), `docs-index.mjs` (local BM25 docs query CLI & section parser), `generate-prototype-index.mjs`.
- **Agent pre-git hooks (`.agents/hooks.json`):** `PreToolUse` (`run_command`) runs `.agents/scripts/guard-git-stage.mjs` + `.agents/scripts/auto-refresh-docs.mjs` (blocks staging PII/secrets, auto-refreshes `design-prototype/INDEX.md` on `git add`/`git commit`, and checks `CODEBASE_MAP.md` drift on `git commit`).
