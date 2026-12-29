> [!WARNING]
> **HISTORICAL / ARCHIVED v1 SPEC — DO NOT USE AS CURRENT SOURCE OF TRUTH.**
> Superseded by live code and active docs: [CODEBASE_MAP.md](../CODEBASE_MAP.md) · [DECISIONS.md](../DECISIONS.md) · [UI_CONTRACTS.md](../UI_CONTRACTS.md) · [DESIGN_TOKENS.md](../../design-prototype/DESIGN_TOKENS.md).

# Git Good — Data Model & Lifecycle Invariants (`v1 impl DATA_MODEL.md`)

> **Storage:** Local-first Room SQLite (`:core:database`) + Preferences DataStore & Tink AEAD/Keystore (`:core:prefs`).  
> **Purpose:** Complete canonical entity shapes, foreign-key policies, classification rules, security invariants, and lifecycle edge cases so `P1-T1` can build Room with zero guesswork.

---

## 1. Conceptual Entity-Relationship Diagram

```mermaid
erDiagram
    EXERCISE_FAMILY ||--o{ EXERCISE : groups
    EXERCISE ||--|{ EXERCISE_VERSION : snapshots
    EXERCISE ||--o{ SOFT_CONSOLIDATION_DISMISSAL : dismisses
    STATION_PRESET ||--o{ EXERCISE : default_for

    BRANCH ||--|{ BRANCH_TEMPLATE_LINK : orders_2_to_7
    WORKOUT_TEMPLATE ||--o{ BRANCH_TEMPLATE_LINK : member_of
    WORKOUT_TEMPLATE ||--|{ TEMPLATE_ITEM : defines
    BRANCH ||--o{ BRANCH_CYCLE : tracks
    BRANCH_CYCLE ||--|{ CYCLE_TEMPLATE_STATE : tracks_status

    DRAFT ||--o{ DRAFT_SECTION : contains
    DRAFT_SECTION ||--|{ DRAFT_EXERCISE : pins_1_or_superset
    DRAFT_EXERCISE ||--o{ DRAFT_SET : stages

    COMMIT ||--|{ COMMIT_SEGMENT : appends_same_day_tz
    COMMIT_SEGMENT ||--|{ COMMIT_SECTION : freezes
    COMMIT_SECTION ||--|{ COMMIT_EXERCISE : freezes
    COMMIT_EXERCISE ||--|{ COMMIT_SET : freezes
    EXERCISE_VERSION ||--o{ COMMIT_SET : referenced_by

    COMMIT_SEGMENT ||--o{ LEDGER_ENTRY : awards_xp_audit_ref
    BODYWEIGHT_RECORD ||--o| LEDGER_ENTRY : daily_checkin_xp
    COMMIT_SET ||--o| PREDICTION_TELEMETRY : logs_set_null_on_delete

    EXERCISE ||--o{ EXERCISE_CALIBRATION : k_e_per_pinned_tuple
    EXERCISE ||--o{ EXERCISE_MUSCLE_SCALE : s_em_per_muscle_tuple
    WORKOUT_TEMPLATE ||--o{ TEMPLATE_MUSCLE_BASELINE : tracks_B_tm
```

---

## 2. Canonical Entity Schemas & Foreign-Key Policies

### Shared Canonical Value Rules
- **`OriginType` Enum:** `TEMPLATE | BLANK | AI | LOCAL_PLAN | COPY | RETRO | IMPORT`.
  - Gemini Planner drafts use `AI`; Local Deterministic Planner drafts use `LOCAL_PLAN`; `Copy Commit` and Stale Draft Option 1 carried-over remainder drafts use `COPY` (`workoutTemplateId = null`, `copiedFromTemplateName` set for display).
- **`PinnedTupleKey` Canonical Format:** Sorted `"dimension=siValue"` pairs joined by `"|"` (e.g., `"distance_m=4.572|duration_s=60"`), or `""` (empty string) when the exercise has `0` pinned metrics. Used consistently as a key across Sets, PRs, Calibration, and Custom Charts.
- **Pagination Keys:** `Commit`, `LedgerEntry`, and `BodyweightRecord` all carry `localDate` AND `createdAtUtc` (epoch millis) + `id` so keyset pagination orders uniformly by `(localDate DESC, createdAtUtc DESC, id DESC)`.

### Entity Field Tables

#### A. Catalog & Equipment
| Entity | Required Fields & Keys |
| :--- | :--- |
| `ExerciseFamily` | `id` (PK), `name`, `reactiveDimension` (enum: `REPS \| DURATION \| DISTANCE \| CYCLES`). |
| `Exercise` | `uuid` (PK), `canonicalName`, `synonymsJson` (`List<String>`), `activeVersionId`, `movementVerb` (`PRESS \| ROW \| FLY \| CURL \| EXTENSION \| RAISE \| PULLDOWN \| COMPOUND \| CONDITIONING`), `equipmentType`, `isHidden: Boolean`, `setupNotes?`, `defaultRestSeconds?`, `defaultStationPresetId?` (FK `SET NULL`), `createdAtUtc`. |
| `ExerciseVersion` | `id` (PK), `exerciseId` (FK), `versionNum: Int`, `majorSubregionRatiosJson` (Primary `1.0`, Secondary `0.25–0.50`, sub-region splits summing to `1.0`), `measurementProfileJson` (`anchorDimension`, `anchorUnitClass`, `reactiveDimension`, `pinnedTrackedDimensions[]`), `familyId` (FK), `systemicCostFactor: Double`, `createdAtUtc`. |
| `SoftConsolidationDismissal` | `id` (PK), `exerciseId` (FK `CASCADE`), `suggestedCanonicalName`, `dismissedAtUtc`. |
| `StationPreset` | `id` (PK), `name`, `pulleyRatio: Double`, `loadMode` (`TOTAL \| PER_HAND \| UNILATERAL`), `baseWeight: Double`, `incrementStep: Double`, `inputUnit` (`LB \| KG \| PSI \| LEVEL`). |

#### B. Planning (Branches, Templates & Cycles)
| Entity | Required Fields & Keys |
| :--- | :--- |
| `Branch` | `id` (PK), `name`, `perMuscleFocusOverridesJson` (`Map<MuscleId, FocusPriority>`), `createdAtUtc`, `updatedAtUtc`. |
| `WorkoutTemplate` | `id` (PK), `name`, `createdAtUtc`, `updatedAtUtc`. |
| `BranchTemplateLink` | `(branchId, templateId)` PK, `sortOrder: Int` — strictly `2–7` templates per `Branch`. |
| `TemplateItem` | `id` (PK), `templateId` (FK `CASCADE`), `sortOrder: Int`, `itemType` (`EXACT_EXERCISE \| MUSCLE_SLOT`), `exerciseId?`, `slotMajorMuscleId?`, `slotSubRegionId?`, `slotMovementVerb?`, `customSectionTitle?`, `targetSetCount: Int`, `reactiveGoalMin: Int`, `reactiveGoalMax: Int`, `warmupSetCount: Int`, `warmupFlagsJson`, `restSecondsOverride?`, `supersetGroupId?`. |
| `BranchCycle` | `id` (PK), `branchId` (FK `CASCADE`), `status` (`OPEN \| CLOSED`), `startedLocalDate`, `closedLocalDate?`, `sequenceIntact: Boolean`. |
| `CycleTemplateState` | `(cycleId, templateId)` PK (FK `CASCADE`), `status` (`PENDING \| COMPLETE \| SKIPPED`), `completedSegmentId?`. |

#### C. Active Workout Draft (At Most 1 Row)
| Entity | Required Fields & Keys |
| :--- | :--- |
| `Draft` | `id` (PK), `state` (`DRAFT \| ACTIVE \| PAUSED` — **`STALE` is derived lazily at read time** when `nowUtc - lastActivityAtUtc > 18h`, never persisted), `originType` (`TEMPLATE \| BLANK \| AI \| LOCAL_PLAN \| COPY`), `originLocalDate`, `workoutTemplateId?`, `branchId?`, `copiedFromTemplateName?`, `effortSlider: Int (0..10)`, `startedAtUtc`, `lastActivityAtUtc`, `firstSetTimestampUtc?`, `elapsedMs: Long`. |
| `DraftSection` | `id` (PK), `draftId` (FK `CASCADE`), `sortOrder: Int`, `isSupersetGroup: Boolean`. |
| `DraftExercise` | `id` (PK), `sectionId` (FK `CASCADE`), `exerciseId`, `exerciseVersionId`, `sortOrder: Int`, `customSectionTitle?`, `restSecondsOverride?`, `stationSnapshotJson`, `isCutShort: Boolean`, `rirFeedback?` (`EASY \| MODERATE \| HARD`), `autoFilledFromMuscleSlotId?`. |
| `DraftSet` | `id` (PK), `draftExerciseId` (FK `CASCADE`), `sequenceIndex: Int`, `exerciseVersionId`, `pinnedTupleKey`, `pinnedValuesJson`, `plannedAnchor?`, `plannedReactive?`, `actualAnchor?`, `actualReactive?`, `isCompleted: Boolean`, `completedAtUtc?`, `isUnilateralSplit: Boolean`, `actualReactiveLeft?`, `actualReactiveRight?`, `stationSnapshotJson`, `attributesJson` (`warmup`, `dropSet`, `failure`, `finisher`, `restPause`), `autoFailureTriggered: Boolean`, `wasSwapped: Boolean`, `predictionTier: Int (0..2)`, `note?`. |

#### D. Commits & Frozen History
| Entity | Required Fields & Keys |
| :--- | :--- |
| `Commit` | `id` (PK), `localDate` *(immutable)*, `timestampUtc`, `createdAtUtc`, `utcOffsetMinutes: Int`, `ianaZoneId`, `seasonId` (`YYYY-Q[1-4]`), `note?` *(optional commit-level note; single-segment debrief note writes to `CommitSegment.debriefNote` and mirrors here; multi-segment commits display & amend per-segment `debriefNote`s)*. |
| `CommitSegment` | `id` (PK), `commitId` (FK `CASCADE`), `segmentIndex: Int`, `originType`, `workoutTemplateId?`, `branchId?`, `cycleId?`, `effortSlider: Int`, `overallSentiment?` (`5-tier enum`), `debriefNote?`, `updateTemplateRequested: Boolean`, `startedAtUtc`, `finishedAtUtc`, `elapsedDurationMs: Long`, `templateCompletionStatus` (`NOT_APPLICABLE \| COMPLETE \| INCOMPLETE`), `finalizationStatus` (`PENDING_DEBRIEF \| FINALIZED`), `lootboxOpened: Boolean`, `frozenLoadsJson?`, `frozenCalibrationDiffJson?`. |
| `CommitSection` | `id` (PK), `segmentId` (FK `CASCADE`), `sortOrder: Int`, `isSupersetGroup: Boolean`. |
| `CommitExercise` | `id` (PK), `sectionId` (FK `CASCADE`), `exerciseId`, `exerciseVersionId`, `canonicalNameSnapshot`, `customSectionTitle?`, `sortOrder: Int`, `restSecondsUsed: Int`, `rirFeedback?`, `isCutShort: Boolean`, `wasSwapped: Boolean`. |
| `CommitSet` | `id` (PK), `commitExerciseId` (FK `CASCADE`), `sequenceIndex: Int`, `exerciseVersionId`, `pinnedTupleKey`, `pinnedValuesJson`, `rawAnchor: Double`, `rawReactive: Int`, `isUnilateralSplit: Boolean`, `actualReactiveLeft?`, `actualReactiveRight?`, `stationSnapshotJson`, `effectiveLoadSi: Double`, `attributesJson`, `note?`, `completedAtUtc`, `setStimulus: Double`, `prFlagsJson`. |
| `PredictionTelemetry` | `id` (PK), `commitSetId?` (**FK `ON DELETE SET NULL`** — telemetry survives Commit hard-delete), `exerciseId`, `exerciseVersionId`, `pinnedTupleKey`, `predictedAnchor`, `predictedReactive`, `predictionTier`, `actualAnchor`, `actualReactive`, `effortSlider`, `intraSessionFatigue`, `rirFeedback?`, `recordedAtUtc`. |

#### E. Progression, Health & Recovery
| Entity | Required Fields & Keys |
| :--- | :--- |
| `LedgerEntry` | `id` (PK), `localDate`, `createdAtUtc`, `seasonId`, `countsTowardSeasonal: Boolean`, `sourceType` (`COMMIT \| AMEND_DELTA \| BODYWEIGHT_CHECKIN \| WEEKLY_CLOSE \| ACHIEVEMENT`), `bucket` (`A \| B`), `xpDelta: Int`, `muscleId?` (non-null for per-muscle Bucket A rows; `null` for Bucket B rows), `commitId?` (**non-cascading audit ref** — survives Commit hard-delete), `segmentId?`, `description`. |
| `AchievementProgress` | `achievementId` (PK — references static v1 catalog in `XpEconomyConfig`), `completionCount: Int`, `currentSiProgress: Double`, `nextSiTarget: Double`, `lastUnlockedAtUtc?`. |
| `QuarterlyRewindSnapshot` | `seasonId` (PK), `startLocalDate`, `endLocalDate`, `viewed: Boolean`, `finalSeasonalAthleteLevel: Int`, `totalSeasonalXp: Int`, `muscleFinalLevelsJson`, `totalCommits: Int`, `totalWorkingSets: Int`, `totalEffectiveTonnageSi: Double`, `totalCardioDistanceSi: Double`, `longestEffectiveStreak: Double`, `completedBranchCyclesCount: Int`, `highlightsJson` (top PRs, Capacity Highs, Nonagon/Sub-Region snapshot, unlocked achievements), `generatedAtUtc`. |
| `BodyweightRecord` | `id` (PK), `timestampUtc`, `createdAtUtc`, `utcOffsetMinutes: Int`, `ianaZoneId`, `localDate`, `rawValue: Double`, `unit` (`LB \| KG`). |
| `RecoveryWindow` | `id` (PK), `type` (`DELOAD \| INJURY \| VACATION`), `startLocalDate`, `endLocalDate?`, `targetMuscleIdsJson`, `targetExerciseIdsJson`, `checkin14dEnabled: Boolean`, `lastCheckinAcknowledgedLocalDate?`, `note?`. |

#### F. Split Calibration, Derived Cache, Analytics & Preferences
| Entity | Required Fields & Keys |
| :--- | :--- |
| `ExerciseCalibration` | `(exerciseId, pinnedTupleKey)` PK, `k_e: Double`, `sessionCount: Int`, `updatedAtUtc`. |
| `ExerciseMuscleScale` | `(exerciseId, pinnedTupleKey, muscleId)` PK, `s_em: Double`, `updatedAtUtc`. |
| `MuscleStrengthIndex` | `(muscleId, anchorUnitClass)` PK, `referenceExerciseId?`, `msi: Double`, `isManualOverride: Boolean`, `updatedAtUtc`. |
| `TemplateMuscleBaseline` | `(templateId, muscleId)` PK, `expectedLoad: Double`, `qualifyingSessionCount: Int`, `updatedAtUtc`. |
| `DerivedDailySnapshot` | `(localDate, muscleId)` PK, `dailyLoad`, `capacity42d`, `acute7d`, `freshness`, `neglectRatio`, `dailySystemicLoad`, `dailyXp`, `commitCount`, `activeRecoveryMask`, `subRegionL1Error`, `subRegionWatermark`. |
| `CustomChartConfig` | `id` (PK), `title`, `axisMode` (`SINGLE \| DUAL`), `primarySeriesJson` (`metric: ChartMetric`, `scopeType`, `scopeId?`, `pinnedTupleKey?`), `secondarySeriesJson?`, `timeframe`, `useViewTimeNormalized: Boolean`, `pinnedToToday: Boolean`, `pinOrder?` (max `2` series/chart, max `5` pinned). `ChartMetric` = `MSI \| CAPACITY \| EST_1RM \| RAW_WEIGHT_REPS \| VOLUME \| BODYWEIGHT \| SENTIMENT \| DENSITY \| XP`. |
| `CachedInsight` | `id` (PK), `ruleId`, `title`, `summary`, `bucketAN: Int`, `bucketBN: Int`, `metricDelta: Double`, `dismissed: Boolean`, `computedAtUtc` (surfaced only if `bucketAN >= 10 && bucketBN >= 10`). |
| `UserPreferences` *(Preferences DataStore)* | `unitSystem` (`IMPERIAL \| METRIC`), `weekStartDay` (`MONDAY` default), `defaultRestSeconds`, `vibrateEnabled`, `vibratePattern`, `vibrateIntensity`, `chimeSound`, `chimeVolume`, `age?`, `sex?`, `stickFigureMode`, `activeBranchId?`, `nonagonTargetSharesMap`, `subRegionTargetSharesMap`, `lastCatchupLocalDate?`, `unviewedRewindSeasonId?`, `pendingInjuryCheckinIds`, `lastExportAtUtc?`, `effectiveStreakRaw: Double`, `consecutiveMissedDays: Int`, `layoffReentryStartLocalDate?`. *(Gemini API key stored separately via Tink AEAD in Keystore-backed DataStore, never exported.)* |

### Ledger Summation & Per-Muscle Allocation Invariant
- **Muscle Lifetime XP (`m`):** `SUM(xpDelta)` where `bucket == A && muscleId == m`.
- **Muscle Seasonal XP (`m`, `season`):** `SUM(xpDelta)` where `bucket == A && muscleId == m && seasonId == season && countsTowardSeasonal == true`.
- **Overall Athlete Lifetime XP:** `SUM(xpDelta)` across ALL `LedgerEntry` rows (both Bucket A per-muscle rows and Bucket B `muscleId == null` rows; zero double-counting because Bucket A rows store allocated muscle shares that sum exactly to total Bucket A XP per `v1 XP_ECONOMY.md` §7 #13).
- **Overall Athlete Seasonal XP (`season`):** `SUM(xpDelta)` where `seasonId == season && countsTowardSeasonal == true`.
- Closed-season amends/deletes and past-season FitNotes imports set `countsTowardSeasonal = false`, guaranteeing Lifetime XP/Levels update while closed Seasonal Levels and archived Rewinds remain untouched.

---

## 3. Stored vs. Frozen vs. Derived Classification & Security Invariants

| Category | Scope | Mutation Rule |
| :--- | :--- | :--- |
| **Stored (Source of Truth)** | Raw Sets, Attributes, Notes, Units, Station snapshots, Exercise Versions, Bodyweight, `0–10` Slider, Debrief inputs, `finalizationStatus`, `lootboxOpened`, Recovery Windows, `PredictionTelemetry` | Raw workout saved on finish (`PENDING_DEBRIEF`); each Debrief input saves immediately; post-finalization edits allowed only via `git commit --amend`. |
| **Frozen at Finalization** | `setStimulus`, `frozenLoadsJson`, `templateCompletionStatus`, `LedgerEntry` rows, PR events, `frozenCalibrationDiffJson`, `QuarterlyRewindSnapshot` | Computed and written **once atomically** on Finalization via `TransactionRunner` using **pre-finalization calibration** for Set Stimulus. |
| **Derived (Materialized Cache)** | `DerivedDailySnapshot`, `MuscleStrengthIndex`, `ExerciseCalibration`, `ExerciseMuscleScale`, view-time normalized charts, Nonagon, Sub-Region bars, `Bodyweight_eff`, `CachedInsight` | Deterministically recomputed forward from earliest mutated `localDate` on Finalize, Amend, Delete, Recovery edit, Merge, or Import. |

- **Security & Privacy:** Single-user local device ownership. Gemini API key encrypted with **Tink AEAD backed by Android Keystore** (never exported in data files, logs, or Room). Outbound Gemini payloads pass through `GeminiPayloadAnonymizer` (zero PII/raw logs). Real `training_data/*.fitnotes` files remain gitignored PII.
- **Immutable `localDate` & Canonical SI:** All gameplay keys off immutable `localDate`. Internal load/distance/PR comparisons use SI (`kg`, `m`, `s`) with `0.25 kg` (`0.5 lb`) PR epsilon. `EffectiveLoad = max(0, (raw * pulley + base) * mode + bwEff)` (`mode = 2` for `PER_HAND`, `1` for `TOTAL`/`UNILATERAL`; `bwEff` = 7d MA if `>= 2` readings in trailing 7d, else last reading).

---

## 4. Key Data Lifecycle & Edge-Case Invariants

1. **Single-Pass Finalization & Pending Lootbox:** `DONE!` / `Finish Workout` writes raw `PENDING_DEBRIEF` (`0 XP`, `lootboxOpened = false`). Intentional Debrief close, `Mutex`-guarded Lazy Catch-Up after crash, or pre-start guard executes `FinalizeSegmentUseCase` once atomically (`FINALIZED`). Unfinalized segments never count toward Levels, Streak, Weekly Close, or Today Hub totals.
2. **Same-Day Multi-Workout Append:** Same `(localDate, utcOffsetMinutes, ianaZoneId)` appends a `CommitSegment`; different timezone on same `localDate` creates a new `Commit`. Both share Per-Day XP Aggregation (`delta-XP`) and per-`localDate` Crit caps.
3. **Hard-Delete & Amend Cascade:** `Delete Commit` hard-deletes `Commit` + child segments/sections/exercises/sets while appending reversing `LedgerEntry` deltas (leaving `LedgerEntry` audit refs and `PredictionTelemetry` intact). Levels resync immediately (including downward drops).
4. **Closed-Season & Prior-Cycle Protection:** Closed-season Amend/Delete/Retro marks ledger deltas `countsTowardSeasonal = false` (Lifetime XP/Level & derived charts only). Retro commits with `localDate < activeCycle.startedLocalDate` never mutate the active Cycle.
5. **Exercise Versioning & Delete/Merge Guardrails:** Edits with `0` commits mutate in place; with `>= 1` commit, only `majorSubregionRatios`, `measurementProfile`, `familyId`, or `systemicCostFactor` spawn `ExerciseVersion (vN+1)` (mid-workout edits apply to future/unlogged sets only). Deleting an exercise with `>= 1` commit is forbidden; merging incompatible Reactive metrics is hard-blocked.
6. **Stale Draft (`> 18h` derived) & Recovery Precedence:** Staleness is derived lazily at read time (`nowUtc - lastActivityAtUtc > 18h`, Elapsed Timer halted at `lastActivityAtUtc`). **Only Stale Option 1** (`Commit Logged & Copy Remaining`) creates a new standalone Draft (`workoutTemplateId = null`, `originType = COPY`, `copiedFromTemplateName`); **Option 3** (`Carry Forward Plan`, 0 logged sets) preserves the existing Draft (retaining `workoutTemplateId`/`branchId`) and updates `originLocalDate` & `lastActivityAtUtc` to today. Overlapping Recovery precedence: **`Layoff Re-Entry (≥42d idle or ≥42d Vacation) > Vacation > Injury > Deload`**.
7. **High-Rep Boundary & Sole 0-Rep Rule:** Manual entry accepts any non-negative integer reps (`0`, `31`, `100+`). Sets with `R > 30` clamp `R_eff = min(R, 30)` for Stimulus, are excluded from `k_e`/`s_{e,m}` curve fitting, and remain exact-rep PR eligible; predictions & decay curves strictly bound `R ∈ [1, 30]` (`∞` above `30`). Sole `0`-rep working set commits with `0` Stimulus, `0 XP`, no Streak credit, and no Template completion.
