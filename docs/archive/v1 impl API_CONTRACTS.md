> [!WARNING]
> **HISTORICAL / ARCHIVED v1 SPEC — DO NOT USE AS CURRENT SOURCE OF TRUTH.**
> Superseded by live code and active docs: [CODEBASE_MAP.md](../CODEBASE_MAP.md) · [DECISIONS.md](../DECISIONS.md) · [UI_CONTRACTS.md](../UI_CONTRACTS.md) · [DESIGN_TOKENS.md](../../design-prototype/DESIGN_TOKENS.md).

# Git Good — Service, UseCase, Store & External API Contracts (`v1 impl API_CONTRACTS.md`)

> **Architecture Note:** All interfaces, DTOs, `AppResult`, `CursorPage`, `TransactionRunner`, and `@Serializable NavRoute`s live in pure-JVM `:core:contracts`. UI ViewModels depend **only** on `:core:contracts` interfaces (backed by in-memory Fakes in `:core:testing` for unit/UI tests and debug walking skeleton).

---

## 1. Standard Envelopes, Error Taxonomy, Pagination & Transaction Boundary

```kotlin
sealed interface AppResult<out T> {
    data class Ok<T>(val value: T) : AppResult<T>
    data class Err(val error: AppError) : AppResult<Nothing>
}
interface TransactionRunner { suspend fun <T> inTransaction(block: suspend () -> T): T }
```

| `AppError` Code | Meaning / Consumer Behavior |
| :--- | :--- |
| `VALIDATION_ERROR(field, reason)` | Domain rule violated (Branch `<2` or `>7` templates, sub-regions `!= 100%`, future `localDate`, `R < 0`, invalid scope-metric pair, `min > max`). |
| `INVARIANT_BLOCKED(code, reason)` | Hard guardrail: delete exercise with `>=1` commit, merge incompatible Reactive metrics, amend removing all sets. |
| `CONFLICT(code, details)` | Active Draft exists when invoking `Copy Commit`. |
| `OFFLINE` / `AUTH_UNCONFIGURED` / `AUTH_INVALID` / `RATE_LIMITED` / `TIMEOUT_20S` / `SCHEMA_INVALID` | Optional Gemini API errors; MUST degrade gracefully while keeping offline Local Planner & manual forms 100% functional. |
| `STORAGE_CORRUPT(details)` / `UNSUPPORTED_SCHEMA_VERSION(found, maxSupported)` | Corrupted `.fitnotes` SQLite, malformed CSV, or invalid/newer-version Data File on Import/Restore; zero DB mutation. |

- **Keyset Pagination (`CursorPage<T>`):** Ordered strictly `(localDate DESC, createdAtUtc DESC, id DESC)`. Page sizes: `30` Commits (`View 21`); `50` Ledger / Bodyweight rows (`View 26`). Shape: `CursorPage(items: List<T>, nextCursor: PageCursor?, hasMore: Boolean)` with `PageCursor(localDate, createdAtUtc, id)`.

---

## 2. Persistence Store Ports (`:core:contracts` → Implemented by `:core:database` & `:core:prefs`)

Pure persistence CRUD/queries only — **zero business math**. Consumed by `:core:domain` UseCases (and directly by ViewModels for simple reads/CRUD).

| Store Port | Operations |
| :--- | :--- |
| `DraftStore` | `observeActiveDraft(): Flow<DraftAggregate?>`, `getActiveDraft(): DraftAggregate?`, `upsertDraft(DraftAggregate)`, `deleteDraft(draftId)`. |
| `CommitStore` | `getCommitsPage(filter, cursor, limit=30): CursorPage<CommitSummaryRow>`, `observeCalendarMonth(yearMonth): Flow<List<DailyProjection>>`, `observeCommitDetail(commitId): Flow<CommitAggregate?>`, `getCommitByDateAndZone(localDate, offsetMin, zoneId): CommitAggregate?`, `getCommitsByDate(localDate): List<CommitAggregate>`, `getCommitsFromDate(fromLocalDate): List<CommitAggregate>`, `getPendingDebriefSegments(): List<CommitSegmentRef>`, `observePendingLootboxes(): Flow<List<PendingLootboxRef>>`, `upsertCommitAggregate(...)`, `updateSegmentDebriefInput(segmentId, patch)`, `markLootboxOpened(segmentId)`, `hardDeleteCommit(commitId)`, `appendPredictionTelemetry(PredictionTelemetry)`. |
| `ExerciseStore` | `observeCatalog(CatalogFilter): Flow<List<ExerciseListItem>>`, `getExerciseWithVersions(exerciseId): ExerciseDetail?`, `getAllExercises(): List<ExerciseWithActiveVersion>`, `findLocalDuplicates(name, muscleIds): List<ExerciseListItem>`, `observeFamilies(): Flow<List<ExerciseFamily>>`, `createFamily(name, reactiveDim): ExerciseFamily`, `upsertExerciseAndVersion(...)`, `bulkSetHidden(ids, hidden)`, `observeConsolidationDismissals(): Flow<Set<String>>`, `dismissConsolidation(exerciseId, suggestedName)`, `migrateExerciseReferences(sourceId, targetId)`, `deleteExercise(exerciseId)`, `observeStationPresets(): Flow<List<StationPreset>>`, `upsertStationPreset(StationPreset)`, `deleteStationPreset(id)`. |
| `BranchTemplateStore` | `observeBranches(): Flow<List<BranchWithTemplates>>`, `observeStandaloneTemplates(): Flow<List<WorkoutTemplate>>`, `getBranch(branchId): BranchWithTemplates?`, `getTemplate(templateId): WorkoutTemplate?`, `upsertTemplate(WorkoutTemplate)`, `deleteTemplate(templateId)`, `upsertBranch(Branch, orderedTemplateIds)`, `deleteBranch(branchId)`, `observeOpenCycle(branchId): Flow<BranchCycleWithStates?>`, `getOpenCycle(branchId): BranchCycleWithStates?`, `upsertCycle(BranchCycleWithStates)`, `getTemplateMuscleBaselines(templateId): List<TemplateMuscleBaseline>`, `upsertTemplateMuscleBaselines(...)`. |
| `LedgerStore` | `getLedgerPage(filter, cursor, limit=50): CursorPage<LedgerEntry>`, `appendEntries(List<LedgerEntry>)`, `getEntriesForCommit(commitId): List<LedgerEntry>`, `getTotalsByMuscleAndSeason(seasonId): XpTotalsSnapshot`, `observeAchievements(): Flow<List<AchievementProgress>>`, `upsertAchievements(...)`, `observeArchivedRewinds(): Flow<List<QuarterlyRewindSummary>>`, `observeRewind(seasonId): Flow<QuarterlyRewindSnapshot?>`, `upsertRewind(QuarterlyRewindSnapshot)`, `markRewindViewed(seasonId)`. |
| `BodyweightStore` | `observeLatest(): Flow<BodyweightRecord?>`, `getRecordsInWindow(fromDate, toDate): List<BodyweightRecord>`, `getBodyweightPage(cursor, limit=50): CursorPage<BodyweightRecord>`, `upsertRecord(BodyweightRecord)`, `deleteRecord(id)`, `hasTodayCheckinLedger(localDate): Boolean`. |
| `RecoveryStore` | `observeAllWindows(): Flow<List<RecoveryWindow>>`, `getWindowsOverlapping(fromDate, toDate): List<RecoveryWindow>`, `upsertWindow(RecoveryWindow)`, `deleteWindow(id)`, `acknowledgeInjuryCheckin(windowId, localDate)`. |
| `CalibrationStore` | `getExerciseCalibration(exerciseId, pinnedTupleKey): ExerciseCalibration?`, `getMuscleScales(exerciseId, pinnedTupleKey): List<ExerciseMuscleScale>`, `getMuscleStrengthIndex(muscleId, unitClass): MuscleStrengthIndex?`, `getAllCalibrationState(): CalibrationSnapshot`, `upsertCalibrationState(...)`. |
| `DerivedCacheStore` | `observeDailySnapshots(fromDate, toDate): Flow<List<DerivedDailySnapshot>>`, `getLatestSnapshots(): List<DerivedDailySnapshot>`, `replaceSnapshotsFrom(fromDate, snapshots)`, `observeInsights(): Flow<List<CachedInsight>>`, `replaceInsights(List<CachedInsight>)`, `dismissInsight(insightId)`. |
| `AnalyticsChartStore` | `observeAllCharts(): Flow<List<CustomChartConfig>>`, `observePinnedCharts(): Flow<List<CustomChartConfig>>`, `getChart(chartId): CustomChartConfig?`, `upsertChart(CustomChartConfig)`, `deleteChart(chartId)`, `updatePinOrder(orderedChartIds)`. |
| `PreferencesStore` & `CredentialStore` | `observePreferences(): Flow<UserPreferences>`, `updatePreferences(transform: (UserPreferences) -> UserPreferences)`. `CredentialStore`: `isGeminiKeyConfigured(): Flow<Boolean>`, `getGeminiApiKey(): String?`, `saveGeminiApiKey(rawKey)`, `clearGeminiApiKey()`. |

---

## 3. Pure Math Engines (`:engine:*`) & Domain UseCases (`:core:domain`)

### A. Pure Stateless Math Engines (`:engine:*` — Called Only by `:core:domain`)
- **`CapacityEngine`:** `computeSetStimulus(set, preFinalizationCalib, effectiveRir)`, `computeSessionLoads(segment, versions)`, `rollDailyEwmAs(fromDate, toDate, dailyLoads, recoveryWindows, priorState)`, `computeNonagon(capacities, targetShares)`, `computeSubRegionBalance(sets, window, targets)`, `computeWorkoutDensity(tonnageSi, elapsedMs)`.
- **`CalibrationEngine`:** `updateCalibration(workingSetsRLeq30, rirMap, sentiment, fatigue, priorState, refCounts13w): CalibrationUpdateResult`, `rescaleForReferenceChange(muscleId, unitClass, newRefId, priorState)`.
- **`PredictionEngine`:** `predictSetTargets(exercise, pinnedTuple, history, calib, freshness, fatigue, effortSlider, deloadActive)`, `evaluateLiveAdjustment(completedWorkingSet, remainingPlannedSets)`, `computeGhostOverload(input, exerciseContext)`, `computeQuickAddSets(pillType, context)`, `scoreSwapCandidates(sourceExercise, candidates, activeInjuries)`, `generateLocalWorkoutPlan(constraints, catalog, freshnessNeglect, injuries, deload)`.
- **`XpLedgerEngine`:** `computeDayAggregationDelta(dayFinalizedSegments, priorDayLedger, streakState, cycleContext, multipliers, config)`, `computeWeeklyCloseBonus(capacities, config)`, `computeLevelFromXp(totalXp, track)`, `buildQuarterlyRewindSnapshot(seasonId, commits, ledger, achievements)`.

### B. Domain UseCase Interfaces (`:core:contracts` → Implemented in `:core:domain`)
| Feature / Flow | UseCase Interface & Operations |
| :--- | :--- |
| **App Catch-Up & Today (`Views 1–4`)** | `RunLazyCatchUpUseCase.runIfNeeded(): AppResult<CatchUpSummary>` *(single-flight `Mutex`, idempotent)*; `ObserveTodayHubUseCase.observe(): Flow<TodayHubSnapshot>`; `ResolveStaleDraftUseCase.resolve(draftId, StaleAction): AppResult<StaleResolution>`; `ObserveTemplatePickerUseCase.observe(): Flow<TemplatePickerState>`; `LogBodyweightUseCase`: `save(id?, rawValue, unit, localDate): AppResult<BodyweightWriteReceipt>`, `delete(id): AppResult<Unit>` *(reverses same-day `+20 XP`)*, `observeSummary(): Flow<BodyweightSummary>`. |
| **Active Workout (`Views 5–11`)** | `StartDraftUseCase.start(LaunchSource, effortSlider): AppResult<DraftId>` *(auto-finalizes any `PENDING_DEBRIEF` first)*; `ObserveActiveDraftUseCase.observe(): Flow<ActiveDraftState?>`; `CompleteSetUseCase`: `completeAsPlanned(setId)`, `completeWithCustom(setId, actualAnchor, actualReactive, left?, right?)`, `uncomplete(setId)`; `MutateDraftUseCase`: `addExerciseSection(exerciseId)`, `addPlannedSets(exerciseId, AddSetsRequest)` *(Quick-Add / Manual / Copy-From-History)*, `editSetMetrics(setId, MetricPatch)`, `toggleSetAttribute(setId, SetAttribute)`, `setSetNote(setId, note?)`, `splitUnilateral(setId, split)`, `deleteSetWithUndo(setId): UndoToken`, `restoreDeletedSet(token)`, `reorderSections(orderedIds)`, `reorderRowsInSection(sectionId, orderedSetIds)`, `mergeSuperset(sourceSectionId, targetSectionId)`, `extractFromSuperset(sectionId, exerciseId)`, `applyLiveAdjustmentChip(setId)`, `dismissLiveAdjustmentChip(setId)`, `setEffortSlider(value0to10)`, `setExerciseRir(draftExerciseId, rir)`, `setExerciseCutShort(draftExerciseId, cutShort)`, `setDraftRestOverride(draftExerciseId, restSec)`, `applyStationToDraft(draftExerciseId, stationSnapshot)`, `discardDraft()`; `ObserveExerciseScrimUseCase.observe(draftExerciseId, pinnedTupleKey?): Flow<ExerciseScrimContext>` + `computeGhostPreview(input): GhostOverloadPreview`; `ApplySwapUseCase`: `getRankedCandidates(draftSetId, SwapFilters): List<SwapCandidate>`, `applySwap(draftSetId, replacementExerciseId, SwapScope): AppResult<Unit>`; `FinishWorkoutUseCase.finish(): AppResult<PendingDebriefRef>`. |
| **Debrief (`View 12`)** | `ObserveDebriefUseCase.observe(commitId, segmentId): Flow<DebriefSnapshot>`; `SaveDebriefInputUseCase.save(segmentId, DebriefInputPatch)`; `FinalizeSegmentUseCase.finalize(segmentId): AppResult<FinalizedReceipt>`; `MarkLootboxOpenedUseCase.markOpened(segmentId)`. |
| **Branches & Planners (`Views 13–17`)** | `ObserveBranchesHubUseCase.observe(): Flow<BranchesHubState>`; `ManageBranchCycleUseCase`: `saveTemplate(TemplateDraft)`, `duplicateTemplate(id)`, `deleteTemplate(id)`, `saveBranch(BranchDraft, setActive)`, `saveBranchProposalAtomic(BranchProposal, setActive)`, `duplicateBranch(id)`, `deleteBranch(id)`, `setActiveBranch(branchId?)`, `markTemplateSkipped(cycleId, templateId)`, `resetCycle(cycleId)`, `computeBalancePreview(templates: List<TemplateDraft>): BalancePreview`; `PlanWorkoutUseCase`: `generateLocal(PlannerConstraints): WorkoutPlanProposal`, `generateGemini(PlannerConstraints, refinement?): AppResult<WorkoutPlanProposal>`, `generateBranchGemini(BranchPrompt, refinement?): AppResult<BranchProposal>`. |
| **Data Lab & Recovery (`Views 18–20, 25`)** | `ObserveDataLabUseCase`: `observeOverview(): Flow<DataLabOverview>`, `observeMuscleDeepDive(muscleId, window, normalized, timeframe): Flow<MuscleDeepDiveState>`, `observePerExerciseDetail(exerciseId, pinnedTupleKey?): Flow<PerExerciseAnalytics>`, `updateSubRegionTargets(muscleId, sharesMap): AppResult<Unit>`, `setManualReferenceOverride(muscleId, unitClass, exerciseId?): AppResult<Unit>`, `previewCustomChart(CustomChartConfig): AppResult<ChartSeriesData>`, `saveCustomChart(CustomChartConfig): AppResult<ChartId>`, `deleteCustomChart(id)`, `setChartPinned(id, pinned)`, `reorderPinnedCharts(orderedIds)`, `dismissInsight(id)`; `ManageRecoveryUseCase`: `observeState(): Flow<RecoveryManagerState>`, `saveWindow(RecoveryWindowDraft): AppResult<Unit>`, `endWindowNow(id)`, `deleteWindow(id)`, `acknowledgeInjuryCheckin(id)`. |
| **History & Import (`Views 21–24`)** | `AmendCommitUseCase.amend(commitId, AmendPatch): AppResult<AmendReceipt>`; `DeleteCommitUseCase.deleteHard(commitId): AppResult<DeleteReceipt>`; `LogRetroWorkoutUseCase.save(RetroDraft): AppResult<FinalizedReceipt>`; `CopyCommitToDraftUseCase.copy(commitId, discardExistingDraft: Boolean): AppResult<DraftId>`; `ImportFitNotesUseCase`: `inspect(FitNotesSource): AppResult<ImportPreview>`, `runAtomicImport(ImportPlan): Flow<ImportProgress>`. |
| **Character (`Views 26–27`)** | `ObserveCharacterUseCase`: `observeSheet(): Flow<CharacterSheetState>`, `observeSubRegionOverlay(muscleId, window): Flow<SubRegionComparison>`, `observeRewindArchive(): Flow<List<QuarterlyRewindSummary>>`, `observeRewind(seasonId): Flow<QuarterlyRewindSnapshot?>`, `markRewindViewed(seasonId)`. |
| **Library (`Views 28–29`)** | `ManageExerciseUseCase`: `observeConsolidationSuggestions(): Flow<List<ConsolidationSuggestion>>`, `applyConsolidation(ConsolidationAction)`, `previewMerge(sourceId, targetId): MergePreview`, `mergeExercises(sourceId, targetId): AppResult<Unit>`, `deleteExercise(id, replacementForTemplatesId?): AppResult<Unit>`, `saveExercise(ExerciseEditDraft, isMidWorkout): AppResult<ExerciseSaveReceipt>`, `assistExerciseWithGemini(seedFields, freeformDesc): AppResult<ExerciseAssistResult>`. |
| **Portability & Cache (`View 30`)** | `ExportDataFileUseCase.exportToUri(destUri: String): AppResult<ExportReceipt>`; `ImportDataFileUseCase`: `inspectUri(srcUri: String): AppResult<DataFileMeta>`, `restoreOverwrite(srcUri: String): AppResult<RestoreReceipt>`; `RecomputeDerivedCacheUseCase.recomputeFrom(fromLocalDate)`. |

---

## 4. Core DTO Shapes (`:core:contracts`)

| DTO | Fields |
| :--- | :--- |
| `LaunchSource` *(sealed)* | `FromTemplate(templateId, branchId?) \| BlankSlate \| FromPlan(planProposal, originType: AI\|LOCAL_PLAN) \| FromCopyCommit(commitId)` |
| `TodayHubSnapshot` | `draftSummary?` (`draftId, derivedState: IDLE\|DRAFT\|ACTIVE\|PAUSED\|STALE, templateName?, originLocalDate, completedSets, totalSets`), `pendingLootboxes[]`, `activeBranchSummary?` (`branchId, name, cycleId, sequenceIntact, templates[], nextExpected?`), `activeRecoveryWindows[]`, `pendingInjuryCheckins[]`, `layoffReentryActive`, `characterSummary` (`seasonalLevel, seasonalXp, seasonalXpToNext, lifetimeLevel, effectiveStreakDisplay, freeRestAllowed, freeRestRemaining, muscleSummaries[9], cardioStaminaRatio, stickFigureMode`), `bodyweightSummary` (`bwEff?, latest?, todayCheckinLogged`), `pinnedCharts[]`, `contributionDays[]`, `unviewedRewindSeasonId?`, `hasArchivedRewinds`. |
| `TemplatePickerState` | `activeBranchId?`, `nextExpectedTemplate?`, `bestFitTemplate?`, `branchTemplates[]`, `standaloneTemplates[]`, `activeDeload`, `injuredMuscleIds[]`, `defaultEffortSlider`. |
| `ActiveDraftState` | `draftId, state, originType, originLocalDate, workoutTemplateId?, effortSlider, completedSetRowsCount, totalSetRowsCount, totalCompletedExercises, totalCompletedReps, sections[]` (`sectionId, isSupersetGroup, exercises[]` → `sets[]` w/ `effectiveLoadPreview`, `isPrFlagged`, `liveAdjustmentChip?`), `synergistPreFatigueWarnings[]`, `showDoneButton: Boolean`. |
| `ExerciseScrimContext` | `exerciseId, canonicalName, customSectionTitle?, setupNotes?, draftRestSeconds, activeVersion, stationSnapshot, todaySets[], quickAddPills[]` (`type, label, previewSets[], enabled`), `availablePinnedTuples[]`, `selectedPinnedTupleKey`, `projectionCurvePoints[]` (`R=1..30`), `multiDayHistory[]`, `prTable[]`, `est1RmTrend[]`, `volumeTrend[]`, `calibrationCard` (`s_em, k_e, msi, tier, sessionCount, clampPct`), `versionHistory[]`. |
| `DebriefSnapshot` | `commitId, segmentId, segmentIndex, totalSegmentsInCommit, localDate, originType, finalizationStatus, lootboxOpened, unansweredRirExercises[], overallSentiment?, debriefNote?, updateTemplateRequested, canUpdateTemplate, workoutDiff?, muscleLoadPercents[], systemicRatio?, capacityHighMuscles[], templateCompletionResult?, subRegionShift?, lootChestItems?` (`bucketA[], bucketB[], deltaNote?, levelUps[]`), `calibrationDiff?`. |
| `BranchesHubState` | `activeBranch?` (`branch, openCycle, templatesWithStatus[], nextExpectedId?`), `inactiveBranches[]`, `standaloneTemplates[]`. |
| `MuscleDeepDiveState` | `muscleId, capacity42d, acute7d, freshness, neglectRatio, coldStartSessions, activeInjury?, heroSeries` (`msi[], capacity[], volume[], effort[], bodyweightOverlay[]`), `decayCurve` (`R=1..30` curve + scatter), `subRegionBalance` (`window, rows[], l1Error`), `top3ReferenceContenders[]`, `rotationMix[]`, `lrAsymmetry?`, `densityTrend[]`, `topExercises[]`, `calibrationInspector` (`msi, currentRef, isManualOverride, exerciseParams[]`). |
| `CharacterSheetState` | `athleteHero` (`seasonalLevel, seasonalXp, seasonalXpToNext, lifetimeLevel, lifetimeXp, lifetimeXpToNext, currentSeasonId, effectiveStreakDisplay, freeRestAllowed, freeRestRemaining, streakStatus, wellRoundedBonus, overloadMomentumBonus, combinedMultiplier, cardioStaminaFill`), `muscleSkillGrid[9]`, `bodyweightSummary`, `achievements[]`, `archivedRewinds[]`. |

---

## 5. External & Platform Contracts (`:infra:*`)

### A. Gemini AI Gateway (`:infra:gemini`) — API-Key-Only, Unary Structured JSON (`20s` Timeout)
- **Auth & Transport:** OkHttp + `kotlinx.serialization`, `POST https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent` with header `x-goog-api-key: <tink_decrypted_key>` (API-key-only; no OAuth). `generationConfig.responseMimeType = "application/json"`, `20s` timeout, cancellable. All payloads pass through `GeminiPayloadAnonymizer`.
- **Methods:** `assistExerciseCreation(seedFields, freeformDesc, benchmarks): AppResult<ExerciseAssistDto>`, `generateSingleWorkoutPlan(constraints, anonymizedState, scope, refinement?): AppResult<WorkoutPlanDto>`, `generateBranchProposal(mode, templateCount_2to7, scope, goalPrompt, refinement?): AppResult<BranchProposalDto>`, `testConnection(): AppResult<Unit>`.

### B. Unified Data File Portability Gateway (`:infra:portability`) — Versioned Full-Data JSON via SAF
- **Format:** Single versioned JSON file (`schemaVersion: Int`, `exportedAtUtc: Long`, `appVersion: String`, full serialized Room + non-secret `UserPreferences` tables; **strictly excludes Gemini API key**). Saved/opened via Android Storage Access Framework (`ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT` — natively works with local storage, Google Drive, etc.). No automatic Drive sync, no OAuth, no separate CSV export.
- **Methods:** `writeDataFile(destUri, payload: FullDataSnapshot): AppResult<ExportReceipt>`, `inspectDataFile(srcUri): AppResult<DataFileMeta>`, `readAndMigrateDataFile(srcUri): AppResult<FullDataSnapshot>` (validates integrity before touching Room; returns `UNSUPPORTED_SCHEMA_VERSION` if `fileVersion > CURRENT_SCHEMA_VERSION`; runs sequential forward migrators if `fileVersion < CURRENT_SCHEMA_VERSION`).

### C. Real-Time / Reactive Service Contracts
| Contract | Stream & Command Methods |
| :--- | :--- |
| `TimerServiceController` (`:infra:timer`) | **Stream:** `timerState: StateFlow<TimerSnapshot>` (`elapsedWorkoutMs, timerMode: REST_COUNTDOWN\|STOPWATCH, restRemainingMs?, restDurationMs, stopwatchMs, stopwatchRunning, isPaused, pendingPauseOnRestZero`, `1s` monotonic `elapsedRealtime()` tick + UTC reboot checkpoints). **Commands:** `startWorkoutTimer(initialElapsedMs)`, `startRestTimer(durationSec)` *(working sets only; never `[W]`)*, `adjustRest(deltaSec)` *(`-30s` clamped `≥0`, `+30s`)*, `skipRest()`, `startStopwatch()`, `pauseStopwatch()`, `resetStopwatch()`, `pauseForHub()` *(rest-timer-aware)*, `resumeFromHub()`, `stopAll()`, `testAlertAudioHaptics()`. Notification actions (`+30s`, `Skip`) invoke the exact same controller. |
| `ImportFitNotesUseCase` (`:core:domain` + `:infra:fitnotes`) | `Flow<ImportProgress>` emitting `Parsing → Deduplicating → Replaying(done, total) → RebuildingCache → Completed(ImportSummaryCard)` inside one `TransactionRunner` transaction (clean rollback on cancel/error). |
| Active Draft & Debounces | Live Adjustment runs asynchronously (`<50ms`) ONLY on working-set completion or inline metric save/dismiss (never mid-keystroke). Scrim (`View 8`) ghost `% Overload` debounces `250ms`; Custom Chart preview (`View 20`) debounces `150ms`; Exercise Selector search (`View 10`) debounces `100ms`. |

---

## 6. Cross-Feature `@Serializable NavRoute` & `SavedStateHandle` Result Keys (`:core:contracts`)

- **Top-Level & Detail Routes:** `TodayHub`, `StaleDraftModal(draftId)`, `TemplatePicker(preselectedTemplateId?)`, `QuickBodyweightModal(editRecordId?, callerContext)`, `ActiveWorkout`, `Debrief(commitId, segmentId, mode: LIVE\|PENDING_LOOTBOX\|HISTORY_REPLAY)`, `BranchesHub`, `ManualTemplateBuilder(templateId?)`, `ManualBranchBuilder(branchId?, fromProposalKey?)`, `CompetingPlanner(initialEffortSlider)`, `AiBranchArchitect`, `DataLabOverview`, `MuscleDeepDive(muscleId, initialExerciseId?)`, `CustomChartBuilder(chartId?)`, `RecoveryWindowManager(focusCheckinWindowId?)`, `WorkoutHistory(pickerMode: Boolean, filterLocalDate?)`, `CommitDetail(commitId, startInAmendMode: Boolean)`, `RetroactiveLogger(initialLocalDate?)`, `FitNotesImportWizard`, `CharacterSheet`, `SubRegionOverlay(muscleId, callerView: TODAY_HUB\|CHARACTER_SHEET)`, `QuarterlyRewind(seasonId?)`, `ExerciseLibrary`, `ExerciseEditor(exerciseId?, seedName?, seedMuscleId?, isMidWorkout: Boolean)`, `StationPresetSheet(mode: DRAFT_APPLY\|LIBRARY_MANAGE\|DEFAULT_PICK, draftExerciseId?)`, `ExerciseSelector(mode: ACTIVE_WORKOUT\|TEMPLATE_BUILDER\|RETRO_LOGGER\|AMEND_COMMIT\|FITNOTES_MAP)`, `SmartSwap(draftSetId)`, `Settings(focusSection?)`.
- **Modal Result `SavedStateHandle` Keys:** `RESULT_SELECTED_EXERCISE_ID`, `RESULT_SELECTED_MUSCLE_SLOT`, `RESULT_CREATED_EXERCISE_ID`, `RESULT_SELECTED_STATION_SNAPSHOT`, `RESULT_PICKED_COMMIT_ID`, `RESULT_BODYWEIGHT_SAVED`.
