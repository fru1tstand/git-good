> [!WARNING]
> **HISTORICAL / ARCHIVED v1 SPEC — DO NOT USE AS CURRENT SOURCE OF TRUTH.**
> Superseded by live code and active docs: [CODEBASE_MAP.md](../CODEBASE_MAP.md) · [DECISIONS.md](../DECISIONS.md) · [UI_CONTRACTS.md](../UI_CONTRACTS.md) · [DESIGN_TOKENS.md](../../design-prototype/DESIGN_TOKENS.md).

# Git Good — Orchestrator Technical Implementation Plan (`v1 impl IMPLEMENTATION_PLAN.md`)

> **Target Stack:** Android (`minSdk 28`, `compileSdk`/`targetSdk 36`, AGP `9.2.1` built-in Kotlin, Gradle `9.4.1`, Java `11`) · Kotlin · Jetpack Compose · Dagger/Hilt · Google-Recommended MVVM (`UI → Domain → Data`) · Room · Preferences DataStore + Tink AEAD  
> **Always-Pass Context (Inject into EVERY Sub-Agent):**
> 1. `docs/v1 impl ARCHITECTURE.md`
> 2. `docs/v1 impl DATA_MODEL.md`
> 3. `docs/v1 impl API_CONTRACTS.md`
> 4. `docs/v1 impl DECISIONS.md`  
> *(Each task below lists additional targeted `docs/v1 *.md` spec sections to inject alongside the 4 Always-Pass docs.)*

---

## Orchestrator Execution Rules

1. **Maximum Parallelism DAG + Incremental Integration:** Once **Phase 0** passes `[GATE P0-REVIEW]` and the Walking Skeleton (`P0-T6`) compiles, the Orchestrator MAY dispatch **Phase 1** (DB schema, seed JSON, prefs, math engines), **Phase 3** (Wave 1 UI against `:core:testing` fakes), and **Phase 4** (Wave 2 UI against fakes) concurrently, followed by **Phase 2** (`:core:domain`, Room Store impls, infra), Milestone **`P3-M1`** (real-stack Today → Workout → Debrief integration), and **Phase 5**.
2. **Zero-Collision File Locks:** Never assign two concurrent sub-agents overlapping `Target Directory / Files`. `P0-T1` pre-creates every module's `build.gradle.kts`, each `:feature:*` module's single `FeatureNavGraph.kt`, and its DI stub; parallel sub-tasks own strictly isolated sub-packages.
3. **Serialized Dependency Catalog Rule:** Sub-agents MUST NOT edit `gradle/libs.versions.toml` or `settings.gradle.kts`. If a sub-agent discovers a missing library, it MUST stop and request it from the Orchestrator, who serializes catalog edits.
4. **Verification Gate Between Phases:** Run `./gradlew :checkModuleBoundaries` and `./gradlew :<module>:testDebugUnitTest` (or `:<module>:test` for pure JVM modules). Enforce the `~250–300` line soft file cap and **"no errors; no new warnings in owned files"**.
5. **PII & Secrets Hygiene:** `training_data/*.fitnotes` and root `secrets.properties` are gitignored. Checked-in tests MUST use **synthetic** fixtures only (local-only tests reading `training_data/` or `secrets.properties` MUST skip via `assumeTrue` when absent). Release builds MUST NEVER embed developer keys.

---

## Phase 0: Extend Existing Android Studio Project, Split Contracts, Testing Fakes & Walking Skeleton

### `P0-T1` — Extend Existing Android Studio Project, `build-logic/` & Full Dependency Catalog
- **Dependencies:** None
- **Target Directory / Files:** `build-logic/**`, existing root `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `secrets.properties.example`, `app/build.gradle.kts`, plus stub `build.gradle.kts`, `AndroidManifest.xml`, `FeatureNavGraph.kt`, and DI stub files for every `:core:*`, `:engine:*`, `:infra:*`, and `:feature:*` module.
- **Required Context:** Always-Pass 4 docs + existing `settings.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`.
- **Definition of Done:**
  - **AGP 9.2.1 Verification First:** Verifies KSP, Hilt, Room Gradle plugin, Compose compiler plugin, and Kotlinx Serialization plugin compatibility with AGP `9.2.1` (built-in Kotlin; Android modules MUST NOT apply `org.jetbrains.kotlin.android`; pure-JVM modules apply `org.jetbrains.kotlin.jvm` aligned to AGP's bundled KGP version).
  - Preserves existing root baseline (`rootProject.name = "Git Good"`, `namespace`/`applicationId = "me.fru1t.gitgood"`, `minSdk = 28`, `compileSdk`/`targetSdk = 36`, `JavaVersion.VERSION_11`). Targets **Java 11** across ALL JVM and Android modules (even when daemon toolchain is 21).
  - Creates `build-logic/` convention plugins: `gitgood.jvm.library`, `gitgood.android.library`, `gitgood.android.feature` (pinning Robolectric test SDK in one place, e.g. SDK 35 if Robolectric lacks SDK 36 support), plus `:checkModuleBoundaries` Gradle task failing builds on any forbidden `project()` dependency from `ARCHITECTURE.md` §3.
  - Declares the complete upfront `gradle/libs.versions.toml` catalog: Compose BOM, Navigation Compose, `hilt-navigation-compose`, `lifecycle-runtime-compose`, Room + Room Gradle plugin (schema export), KSP, Hilt, Preferences DataStore, Tink, `kotlinx-serialization`, `kotlinx-coroutines(-test)`, OkHttp + MockWebServer, JUnit, Turbine, Robolectric, Compose UI test, `javax.inject`.
  - Adds `secrets.properties.example` (`GEMINI_DEV_API_KEY=`) and configures debug-only BuildConfig/test property lookup (never embedded in release builds).
  - `./gradlew tasks` and `./gradlew :checkModuleBoundaries` pass cleanly.

### `P0-T2` — Core Domain Models, Muscle Taxonomy & Centralized `XpEconomyConfig`
- **Dependencies:** `P0-T1`
- **Target Directory / Files:** `core/model/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 PRD.md` (§1.3, §2.1–§2.3), `docs/v1 XP_ECONOMY.md` (full, incl. §7 addendum).
- **Definition of Done:**
  - Pure JVM (`Java 11`, zero `android.*`). All canonical entities, `OriginType` (`TEMPLATE|BLANK|AI|LOCAL_PLAN|COPY|RETRO|IMPORT`), `PinnedTupleKey` formatter/parser, 9 `MajorMuscleGroup`s + Sub-Regions with default shares summing to `1.0`, `MeasurementProfile`, `StationPreset`, `SetAttributes`, `RecoveryWindowType`, `FinalizationStatus`, `DraftState` (persisted `DRAFT|ACTIVE|PAUSED`, derived `DerivedDraftState` adding `STALE`), `UnitSystem`, `ChartMetric`, and static v1 Achievement catalog.
  - Centralized `XpEconomyConfig` mirroring every constant in `docs/v1 XP_ECONOMY.md` §§1–7.
  - SI conversion utilities (`lb↔kg`, `mi↔km`, `0.25 kg` PR epsilon) and pure `EffectiveLoad` formula.
  - `./gradlew :core:model:test` verifies share sums (`= 1.0`), SI/epsilon math, `PinnedTupleKey` canonicalization, and `EffectiveLoad` clamping.

### `P0-T3a` — Contracts Split A: Envelopes, `NavRoute`s, Active Workout & Timer
- **Dependencies:** `P0-T2`
- **Target Directory / Files:** `core/contracts/src/main/kotlin/me/fru1t/gitgood/core/contracts/{common,nav,workout}/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (§0, Views 1–11), `docs/v1 PRD.md` (§3 CUJ 1, 2, 4), `docs/v1 INTERACTION_SPEC.md`.
- **Definition of Done:**
  - `AppResult<T>`, `AppError`, `CursorPage<T>`, `PageCursor`, `TransactionRunner`, `DispatcherProvider`, `ClockProvider`.
  - Complete `@Serializable NavRoute` hierarchy + `SavedStateHandle` modal result keys from `API_CONTRACTS.md` §6.
  - `DraftStore`, `PredictionEngine` interface, `TimerServiceController` (with full command methods & `TimerSnapshot`), `StartDraftUseCase`, `ObserveActiveDraftUseCase`, `CompleteSetUseCase`, `MutateDraftUseCase`, `ObserveExerciseScrimUseCase`, `ApplySwapUseCase`, `FinishWorkoutUseCase`, `ResolveStaleDraftUseCase`, `ObserveTodayHubUseCase`, `ObserveTemplatePickerUseCase`, `LogBodyweightUseCase`, and all associated DTOs (`LaunchSource`, `TodayHubSnapshot`, `TemplatePickerState`, `ActiveDraftState`, `ExerciseScrimContext`).

### `P0-T3b` — Contracts Split B: Debrief, History, FitNotes & Branches/Planners
- **Dependencies:** `P0-T2`
- **Target Directory / Files:** `core/contracts/src/main/kotlin/me/fru1t/gitgood/core/contracts/{debrief,history,branches}/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (Views 12–17, 21–24), `docs/v1 PRD.md` (§3 CUJ 3, 5, 6).
- **Definition of Done:**
  - `CommitStore`, `BranchTemplateStore`, `GeminiGateway`, `FitNotesSourceReader`.
  - `ObserveDebriefUseCase`, `SaveDebriefInputUseCase`, `FinalizeSegmentUseCase`, `MarkLootboxOpenedUseCase`, `ObserveBranchesHubUseCase`, `ManageBranchCycleUseCase`, `PlanWorkoutUseCase`, `AmendCommitUseCase`, `DeleteCommitUseCase`, `LogRetroWorkoutUseCase`, `CopyCommitToDraftUseCase`, `ImportFitNotesUseCase`, and all DTOs (`DebriefSnapshot`, `BranchesHubState`, `ImportProgress` with `REBUILDING_CACHE`, `BranchProposal`, `WorkoutPlanProposal`).

### `P0-T3c` — Contracts Split C: Data Lab, Recovery, Character, Library, Settings & Portability
- **Dependencies:** `P0-T2`
- **Target Directory / Files:** `core/contracts/src/main/kotlin/me/fru1t/gitgood/core/contracts/{datalab,character,library,settings}/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (Views 18–20, 25–30), `docs/v1 PRD.md` (§2.1–§2.4, §4, §5.2).
- **Definition of Done:**
  - `ExerciseStore`, `LedgerStore`, `BodyweightStore`, `RecoveryStore`, `CalibrationStore`, `DerivedCacheStore`, `AnalyticsChartStore`, `PreferencesStore`, `CredentialStore`, `DataFilePortabilityGateway`.
  - `CapacityEngine`, `CalibrationEngine`, `XpLedgerEngine` interfaces; `RunLazyCatchUpUseCase`, `RecomputeDerivedCacheUseCase`, `ObserveDataLabUseCase`, `ManageRecoveryUseCase`, `ObserveCharacterUseCase`, `ManageExerciseUseCase`, `ExportDataFileUseCase`, `ImportDataFileUseCase`, and DTOs (`MuscleDeepDiveState`, `CharacterSheetState`, `DataLabOverview`, `FullDataSnapshot`, `DataFileMeta`).
  - `./gradlew :core:contracts:test` passes cleanly after `P0-T3a/b/c`.

### `P0-T4` — Structural Compose Common Primitives
- **Dependencies:** `P0-T3a`
- **Target Directory / Files:** `core/ui-common/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 INTERACTION_SPEC.md` (§3).
- **Definition of Done:**
  - Unstyled structural composables: `StateHost` (`Loading|Empty|Error|Success`), `SweatyThumbNumpad` (supports arbitrary non-negative integer reps `0`, `31`, `100+` and signed relative loads), `ModalScrimScaffold`, `RowOverflowFallbackMenu` (`⋮` accessibility menu), `ConfirmationDialog`, `DurationPickerDialog`, unit formatting helpers.
  - Robolectric Compose UI tests verifying numpad validation (negative reps rejected, `0` and `>30` allowed, negative load allowed only for relative-BW).

### `P0-T5` — Pure-JVM In-Memory Fakes & Synthetic Fixtures (`:core:testing`)
- **Dependencies:** `P0-T3a`, `P0-T3b`, `P0-T3c`
- **Target Directory / Files:** `core/testing/**`
- **Required Context:** Always-Pass 4 docs.
- **Definition of Done:**
  - Pure JVM (`Java 11`) in-memory implementations of all Store ports, `FakeTransactionRunner`, `FakeClockProvider`, `FakeDispatcherProvider`, `FakeTimerServiceController`, `FakeGeminiGateway`, `FakeDataFilePortabilityGateway`, `FakeFitNotesSourceReader`, plus deterministic fake UseCase/fixture builders (including synthetic FitNotes SQLite/CSV dataset builders — zero real PII).
  - `./gradlew :core:testing:test` verifies Fake pagination cursors and transaction rollback behavior.

### `[GATE P0-REVIEW]` — Mandatory Orchestrator & Kodlee Review Gate
- **Dependencies:** `P0-T1`, `P0-T2`, `P0-T3a`, `P0-T3b`, `P0-T3c`, `P0-T4`, `P0-T5`
- **Gate Criteria:**
  1. Kodlee reviews and approves `docs/v1 XP_ECONOMY.md` §7 proposed defaults (updating `XpEconomyConfig` if any value is tweaked).
  2. Orchestrator verifies `:core:contracts` DTOs, Store ports, UseCases, and `NavRoute`s compile cleanly and pass `:checkModuleBoundaries` before fanning out Phases 1, 3, and 4.

### `P0-T6` — `:app` Walking Skeleton (Fake-Backed `NavHost`)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `app/src/main/java/me/fru1t/gitgood/{GitGoodApp.kt,MainActivity.kt,nav/AppNavHost.kt,di/FakeBindingsModule.kt}`
- **Required Context:** Always-Pass 4 docs.
- **Definition of Done:**
  - Minimal `@HiltAndroidApp`, `MainActivity`, and `AppNavHost` hosting every pre-stubbed `:feature:*` `FeatureNavGraph`, wired to `:core:testing` fakes so each UI feature slice can launch and navigate immediately as it lands.
  - `./gradlew :app:assembleDebug` succeeds.

---

## Phase 1: Room Schema, Curated Seed Asset, Preferences/Tink & Pure-JVM Math Engines

*(All 9 tasks run in parallel once `[GATE P0-REVIEW]` passes!)*

### `P1-T1` — Room Database Schema, Entities, DAOs, `RoomTransactionRunner` & Seed Loader
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `core/database/src/main/kotlin/me/fru1t/gitgood/core/database/{db,entity,dao,converter,seedloader}/**`, `core/database/src/test/kotlin/me/fru1t/gitgood/core/database/schema/**`
- **Required Context:** Always-Pass 4 docs.
- **Definition of Done:**
  - Room `@Database` (`exportSchema = true` via Room Gradle plugin) implementing EVERY table, column, index, split calibration table (`ExerciseCalibration`, `ExerciseMuscleScale`, `MuscleStrengthIndex`), and FK policy (`Commit` cascade, `LedgerEntry.commitId` non-cascading audit ref, `PredictionTelemetry.commitSetId` `ON DELETE SET NULL`) from `DATA_MODEL.md`.
  - Keyset-paginated DAO queries ordered `(local_date DESC, created_at_utc DESC, id DESC)` (`30` commits, `50` ledger/BW) and `DailyProjection` queries.
  - `RoomTransactionRunner` implementing `TransactionRunner` via `db.withTransaction { ... }`, plus idempotent `CatalogSeedLoader` parsing `assets/catalog/curated_exercises.json` on first DB open.
  - Robolectric JVM tests validating DAO queries, pagination, cascade/SET NULL/non-cascade FK rules, and schema export JSON.

### `P1-T2` — Curated Exercise Catalog JSON (`~200–250` Exercises + Synonyms) & Pure Validator
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `core/database/src/main/assets/catalog/**`, `core/database/src/test/kotlin/me/fru1t/gitgood/core/database/catalog/**` *(zero Kotlin files in `src/main` — zero collision with `P1-T1`)*
- **Required Context:** Always-Pass 4 docs + `docs/v1 PRD.md` (§2.2, §2.3), `docs/v1 XP_ECONOMY.md` (§1).
- **Definition of Done:**
  - `curated_exercises.json` with `200–250` exercises across all 9 Major Muscle Groups, movement verbs, equipment types, FitNotes-friendly synonym dictionary, `ExerciseVersion v1` Primary/Secondary/Sub-Region ratios summing strictly to `1.0`, Systemic Cost Factors (`0.5–2.0`), Modular Measurement Profiles (Load×Reps, Bodyweight±Relative, PSI, Isometric, Conditioning), and top `5–10` per muscle enabled (`isHidden = false`).
  - Pure JVM test validating every entry's UUID uniqueness, ratio sums, positive Systemic Cost, valid Anchor/Reactive profile, and `5–10` enabled per muscle.

### `P1-T3` — Preferences DataStore & Tink AEAD Keystore Credential Vault (`:core:prefs`)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `core/prefs/**`
- **Required Context:** Always-Pass 4 docs.
- **Definition of Done:**
  - `PreferencesStoreImpl` backed by **Preferences DataStore** (no Proto DataStore) storing every `UserPreferences` field from `DATA_MODEL.md` §2F (no Drive fields).
  - `CredentialStoreImpl` encrypting the Gemini API key with **Tink AEAD backed by Android Keystore** (NO `EncryptedSharedPreferences`; API-key-only; excluded from data exports).
  - Robolectric unit tests verifying defaults, Nonagon/Sub-Region share validation (`= 1.0`), and API key encrypt/decrypt/clear round-trip.

### `P1-T4` — Capacity Engine (`:engine:capacity`, Pure JVM)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `engine/capacity/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 PRD.md` (§2.1, §2.2, §5.3), `docs/v1 XP_ECONOMY.md` (§1, §7 #1–3, #5, #8, #11).
- **Definition of Done:**
  - Pure JVM (`Java 11`, `@Inject`, zero `android.*`). Implements `Set Stimulus` (`R_eff = min(R, 30)`, Tier 0 `ρ = 0.80`, `Warmup = 0`, `DropSet 0.75×` fatigue weight, unilateral mean `(L+R)/2`, fallback `2.0 RIR`), `Session Muscle Load`, `Session Systemic Load`, daily EWMAs (`α = 1 - exp(-1/τ)`), Freshness, Neglect, Active threshold (`≥ 0.15`), Nonagon $N_m$, Sub-Region target-vs-actual (`7d`/`42d`/`Season`) & L1 error/hysteresis, Workout Density (`+ 0.75 min`), Capacity High (`90d`, `+5%`), Cold Start (`< 6`), Age/Sex Population Floors, Layoff 14d ramp, and strict Recovery precedence (`Layoff > Vacation > Injury > Deload`).
  - `./gradlew :engine:capacity:test` verifies all formulas, boundary cases (`R=0, 1, 50`), recovery precedence, and incremental vs full-replay equivalence.

### `P1-T5` — Calibration Engine (`:engine:calibration`, Pure JVM)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `engine/calibration/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 PRD.md` (§2.3, §2.4, §5.3), `docs/v1 XP_ECONOMY.md` (§2, §7 #4).
- **Definition of Done:**
  - Pure JVM (`Java 11`, `@Inject`). Implements EMA (`α = 0.20`) updates for `ExerciseCalibration(k_e)` and `ExerciseMuscleScale(s_em)` per `(exerciseId, pinnedTupleKey)` with `±15%` (sessions `1–5`) / `±5%` (`6+`) clamp, strictly excluding `R > 30`, `[W]`, `[D]`, `RP`, `Finisher`, `Cut Short`, handling `0`-rep upper bound & unilateral `min(L, R)`.
  - Implements RIR back-inference (`v1 XP_ECONOMY.md` §7 #4), Signal Precedence (`0.25×` sentiment), rolling `13-week` (`91d`) `+2` hysteresis Reference Anchor per `(muscleId, anchorUnitClass)`, Top-3 contenders, manual override, and exact continuity rescaling (`s' = s / s_r'`, `MSI' = MSI * s_r'`).
  - `./gradlew :engine:calibration:test` verifies `R > 30` exclusion, convergence, clamp bounds, and exact `MSI` invariance on re-anchor.

### `P1-T6` — Prediction Engine & Local Deterministic Planner (`:engine:prediction`, Pure JVM)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `engine/prediction/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 PRD.md` (§2.4, CUJ 3, CUJ 4), `docs/v1 XP_ECONOMY.md` (§2, §7 #1, #8, #9).
- **Definition of Done:**
  - Pure JVM (`Java 11`, `@Inject`). Implements $A(R) = A_{1,e} \cdot R^{-k_e}$ strictly bounded to `R ∈ [1, 30]` (`isInfinity` above `30`), Tiers 0–2 (`φ(F)` fatigue, Freshness, `0–10` Slider, Deload `-40%` sets / `-10%` Anchor, Layoff 14d Anchor ramp), Quick-Add pill schemes (`§7 #9`), `% Overload` ghost preview, Live Adjustment Layer (`≥ 2` reactive divergence on working sets only), **Smart Swap candidate scoring only** (`% Overlap` + Injury exclusion — mutation lives in `:core:domain`), Local Deterministic Planner (`Σ(sets×45s) + Σ(rest) + 2 min/ex`, lock-and-reroll), and neglect-aware Muscle Slot auto-fill.
  - `./gradlew :engine:prediction:test` verifies Tiers 0–2, `∞` boundary, Live Adjustment threshold, Swap scoring, and Local Planner determinism.

### `P1-T7a` — XP Engine Part A: Bucket A, `M_cap`, Multipliers, Crits & Per-Muscle Allocation
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `engine/xp/src/main/kotlin/me/fru1t/gitgood/engine/xp/bucketa/**`, `engine/xp/src/test/kotlin/me/fru1t/gitgood/engine/xp/bucketa/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 PRD.md` (§4), `docs/v1 XP_ECONOMY.md` (§1 `M_cap`, §4 Bucket A, §5, §6, §7 #12–13).
- **Definition of Done:**
  - Implements Base Working Set Stimulus XP (`18 XP`/unit), Stimulus-scaled Exercise Success (`+20 × S_ex_norm`) & Exercise Failure (`+15` → `+10` floor), single-pass `M_cap(r)` with marginal-only taper above `r = 1.50`, un-scaled PR & Capacity High Crits (`+45 XP`, capped per `local_date`, Cold-Start `n/6` & Layoff `d/14` dampeners), Well-Rounded + Overload Momentum additive cap (`≤ 1.20×`), and exact per-muscle allocation (`§7 #13`).
  - Unit tests verifying the exact Reference-Session & Anti-Farming Audits (`v1 XP_ECONOMY.md` §6) and zero Athlete/Muscle Bucket A drift.

### `P1-T7b` — XP Engine Part B: Bucket B, Streak Decay, Achievements & Weekly Close
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `engine/xp/src/main/kotlin/me/fru1t/gitgood/engine/xp/bucketb/**`, `engine/xp/src/test/kotlin/me/fru1t/gitgood/engine/xp/bucketb/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 PRD.md` (§4), `docs/v1 XP_ECONOMY.md` (§4 Bucket B, §7 #6, #7, #10, #11).
- **Definition of Done:**
  - Implements floating-point `effective_streak_raw` (`1..3` cadence grace, `×0.65`/day decay, day `8+` hard reset, Vacation/Deload freeze), Effort-Scaled Feedback (`32 × min(r, 1.0)`), Multi-Muscle (`≥25%` gate, cap 3), Sequential Template/Branch & balance-scaled Branch Completion (`+40..+150`), Weekly Close Non-Zero All-Muscles (`+35`), Sub-Region Balance w/ watermark hysteresis (`+30`, 1×/muscle/7d), Shake Off the Rust (`+35`, 1×/muscle/14d), Superset Density (`+25`), Smart Improviser (`+15`), First Commit of Week (`+40`), Bodyweight Check-In (`+20`), and all concrete v1 SI Achievements (`§7 #10`).
  - Unit tests verifying streak decay/reset/freeze, hysteresis anti-oscillation, and SI achievement unit invariance.

### `P1-T7c` — XP Engine Part C: Same-Day Delta-XP, 4 Level Tracks & Quarterly Rewind Builder
- **Dependencies:** `P1-T7a`, `P1-T7b`
- **Target Directory / Files:** `engine/xp/src/main/kotlin/me/fru1t/gitgood/engine/xp/ledger/**`, `engine/xp/src/test/kotlin/me/fru1t/gitgood/engine/xp/ledger/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 PRD.md` (§4), `docs/v1 XP_ECONOMY.md` (§3, §7 #12–13).
- **Definition of Done:**
  - Implements Per-Day XP Aggregation delta-XP (`day_xp_after - day_xp_before`, day systemic baseline = sum of distinct Templates or `max` if identical Template repeated), per-day Crit cap enforcement, `countsTowardSeasonal` tagging, 4 infinite Level tracks strictly synced from Ledger sums (including downward level drops), and immutable `QuarterlyRewindSnapshot` builder.
  - Unit tests verifying same-day split-session delta-XP equivalence, downward level drops, and closed-season `countsTowardSeasonal = false` isolation.

---

## Phase 2: Pure-JVM Domain Layer (`:core:domain`), Room Store Impls & Platform Infra

*(All tasks compile strictly against `:core:contracts` — run in parallel once their Phase 1 dependencies pass!)*

### `P2-T1a` — `:core:domain` Active Workout UseCases & Pure Draft Transforms
- **Dependencies:** `P1-T4`, `P1-T6`
- **Target Directory / Files:** `core/domain/src/main/kotlin/me/fru1t/gitgood/core/domain/workout/**`, `core/domain/src/test/kotlin/me/fru1t/gitgood/core/domain/workout/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 PRD.md` (§2.3, §5.4), `docs/v1 STRUCTURAL_UI_SPEC.md` (Views 2, 5–11), `docs/v1 INTERACTION_SPEC.md`.
- **Definition of Done:**
  - Implements `StartDraftUseCase` (calls `FinalizeSegmentUseCase` on any `PENDING_DEBRIEF` first; resolves Muscle Slots), `ObserveActiveDraftUseCase` (derives `STALE` lazily `> 18h` at read time), `CompleteSetUseCase` (PR check w/ `0.25 kg` epsilon, at-most-once auto-failure rule respecting `[W]`/`[D]`/`RP`/`Finisher`/`Cut Short`, out-of-order completed-row resequencing, PredictionTelemetry append, Working-only Rest Timer trigger, async Live Adjustment chip eval), `MutateDraftUseCase` (riffle-merge superset/extract, 5s undo token, effort slider recompute on uncompleted rows only, Draft-only rest override), `ObserveExerciseScrimUseCase`, `ApplySwapUseCase` (`This Set Only` vs `Remaining Sets` + superset link), `ResolveStaleDraftUseCase` (Option 1 standalone `COPY`, Option 3 preserves Draft), and `CopyCommitToDraftUseCase`.
  - Pure JVM unit tests against `:core:testing` fakes verifying auto-failure manual-clear non-retrigger, riffle-merge uneven tails, completed-row resequencing, and Stale Option 1 vs Option 3.

### `P2-T1b` — `:core:domain` Finish, Single-Pass Finalization, Branch Cycle SM & Planners
- **Dependencies:** `P1-T4`, `P1-T5`, `P1-T6`, `P1-T7c`
- **Target Directory / Files:** `core/domain/src/main/kotlin/me/fru1t/gitgood/core/domain/finalization/**`, `core/domain/src/test/kotlin/me/fru1t/gitgood/core/domain/finalization/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 PRD.md` (§3 CUJ 3/5, §5.4), `docs/v1 STRUCTURAL_UI_SPEC.md` (Views 3, 12–17).
- **Definition of Done:**
  - Implements `FinishWorkoutUseCase` (same-day same-timezone `CommitSegment` append vs cross-timezone new `Commit`, `PENDING_DEBRIEF`, `0 XP`, stop timers, clear Draft), `ObserveDebriefUseCase`, `SaveDebriefInputUseCase` (immediate per-answer persistence), `MarkLootboxOpenedUseCase`.
  - Implements `FinalizeSegmentUseCase` inside `TransactionRunner`: (1) fallbacks (`2.0 RIR`), (2) Capacity & PRs using **pre-finalization calibration snapshot**, (3) `BranchCycleStateMachine` (Tier 0 auto-complete except sole `0`-rep, `≥80%`/`≥50%` Deload, cross-Branch commit breaks old `sequenceIntact` & switches `activeBranchId`), (4) Calibration Engine update, (5) XP & Ledger Per-Day delta, (6) `"Update Workout Template"` write-back (never weights), (7) freeze `FINALIZED`.
  - Implements `ManageBranchCycleUseCase` (`2–7` template guard, mid-cycle sync, UI branch switch does NOT break `sequenceIntact`), `ObserveBranchesHubUseCase`, `ObserveTemplatePickerUseCase`, and `PlanWorkoutUseCase` (Local + Gemini + atomic save).
  - Pure JVM unit tests verifying pre-finalization Stimulus order, sole `0`-rep receipt, cross-Branch commit vs UI switch, and same-day segment append.

### `P2-T1c` — `:core:domain` Single-Flight Lazy Catch-Up, Derived Cache & Analytics UseCases
- **Dependencies:** `P1-T4`, `P1-T5`, `P1-T7c`, `P2-T1b`
- **Target Directory / Files:** `core/domain/src/main/kotlin/me/fru1t/gitgood/core/domain/analytics/**`, `core/domain/src/test/kotlin/me/fru1t/gitgood/core/domain/analytics/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 PRD.md` (§5.2), `docs/v1 STRUCTURAL_UI_SPEC.md` (§0.2, Views 1, 18–20, 25–27).
- **Definition of Done:**
  - Implements `RunLazyCatchUpUseCase` guarded by a single-flight `Mutex` with fast idempotent no-op path: (1) finalize crashed `PENDING_DEBRIEF` segments first (leaving `lootboxOpened = false`), then (2) chronological missed days (Recovery precedence, Deload auto-expiry, Injury `14d` check-in flags, daily EWMAs, Streak decay/Layoff), Weekly Close, and Quarterly Rollover (immutable Rewind + Seasonal reset to Lv. 1).
  - Implements `RecomputeDerivedCacheUseCase` on `DispatcherProvider.default`, pure `InsightsMiner` (fixed deterministic suite strictly gated by `bucketAN >= 10 && bucketBN >= 10`), `ObserveTodayHubUseCase`, `ObserveDataLabUseCase` (view-time normalized async charts, manual reference override rescale, `2`-series/`5`-pinned validation), `ObserveCharacterUseCase`, and `ManageRecoveryUseCase` (Vacation `7d` retro clamp, `≥42d` Layoff).
  - Pure JVM unit tests verifying concurrent `Mutex` catch-up calls never double-roll, crashed `PENDING_DEBRIEF` finalizes before quarter boundary, and `N >= 10` insights gate.

### `P2-T1d` — `:core:domain` Amend, Hard-Delete, Retro, Bodyweight, Exercise, FitNotes & Portability UseCases
- **Dependencies:** `P1-T4`, `P1-T5`, `P1-T7c`, `P2-T1b`, `P2-T1c`
- **Target Directory / Files:** `core/domain/src/main/kotlin/me/fru1t/gitgood/core/domain/management/**`, `core/domain/src/test/kotlin/me/fru1t/gitgood/core/domain/management/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 PRD.md` (§2.3, §5.2, §5.5), `docs/v1 STRUCTURAL_UI_SPEC.md` (Views 4, 22–24, 28–30).
- **Definition of Done:**
  - Implements `AmendCommitUseCase` (blocks 0-set amend, appends delta ledger, downward Level sync, Closed-Season `countsTowardSeasonal = false`, active Cycle flip if `localDate >= startedLocalDate`), `DeleteCommitUseCase` (hard-delete + reversing delta ledger), `LogRetroWorkoutUseCase` (immediate `FINALIZED`, Prior-Cycle protection, Closed-Season Lifetime-only).
  - Implements `LogBodyweightUseCase` (create/edit/delete; delete reverses same-day `+20 XP`; `Bodyweight_eff` 7d MA vs last reading), `ManageExerciseUseCase` (versioning rules, mid-workout future-sets-only, delete guardrails, merge migration + hard-block on incompatible Reactive metrics, Soft Consolidation, Gemini Assist + local duplicate scan).
  - Implements `ImportFitNotesUseCase` (set-bag dedup fingerprint, editable `<65%` warmup inference, single atomic `TransactionRunner` batch replay streaming `PARSING → DEDUPLICATING → REPLAYING → REBUILDING_CACHE → COMPLETED`, `FINALIZED` + `lootboxOpened = true`, clean rollback on cancel) and `ExportDataFileUseCase` / `ImportDataFileUseCase` (atomic overwrite restore + stop Draft/Timer + rebuild derived cache).
  - Pure JVM unit tests verifying Closed-Season amend, Prior-Cycle protection, incompatible-Reactive merge block, BW delete XP reversal, and FitNotes cancel rollback.

### `P2-T2a` — Room Store Impls Group A: Exercise, Station, Branch/Template & Draft
- **Dependencies:** `P1-T1`, `P1-T3`
- **Target Directory / Files:** `core/database/src/main/kotlin/me/fru1t/gitgood/core/database/store/planning/**`, `core/database/src/test/kotlin/me/fru1t/gitgood/core/database/store/planning/**`
- **Required Context:** Always-Pass 4 docs.
- **Definition of Done:**
  - Implements `ExerciseStore`, `BranchTemplateStore`, and `DraftStore` backed purely by Room DAOs (**zero business math**).
  - Robolectric JVM tests verifying CRUD, `migrateExerciseReferences`, `bulkSetHidden`, and Draft aggregate round-trips.

### `P2-T2b` — Room Store Impls Group B: Commit, Ledger, Bodyweight & Recovery
- **Dependencies:** `P1-T1`
- **Target Directory / Files:** `core/database/src/main/kotlin/me/fru1t/gitgood/core/database/store/history/**`, `core/database/src/test/kotlin/me/fru1t/gitgood/core/database/store/history/**`
- **Required Context:** Always-Pass 4 docs.
- **Definition of Done:**
  - Implements `CommitStore`, `LedgerStore`, `BodyweightStore`, and `RecoveryStore` backed purely by Room DAOs (**zero business math**).
  - Robolectric JVM tests verifying keyset pagination (`30` commits / `50` ledger & BW), `countsTowardSeasonal` sums, and `Commit` hard-delete preserving `LedgerEntry` & `PredictionTelemetry`.

### `P2-T2c` — Room Store Impls Group C: Calibration, DerivedCache, AnalyticsChart & Room Hilt DI
- **Dependencies:** `P1-T1`, `P2-T2a`, `P2-T2b`
- **Target Directory / Files:** `core/database/src/main/kotlin/me/fru1t/gitgood/core/database/store/analytics/**`, `core/database/src/main/kotlin/me/fru1t/gitgood/core/database/di/**`, `core/database/src/test/kotlin/me/fru1t/gitgood/core/database/store/analytics/**`
- **Required Context:** Always-Pass 4 docs.
- **Definition of Done:**
  - Implements `CalibrationStore`, `DerivedCacheStore`, and `AnalyticsChartStore` + `DatabaseModule` binding all Store ports and `RoomTransactionRunner` in Hilt.
  - Robolectric JVM tests verifying split calibration table round-trips, `replaceSnapshotsFrom`, and pinned chart ordering.

### `P2-T3` — Foreground Monotonic Timer Service (`:infra:timer`)
- **Dependencies:** `[GATE P0-REVIEW]`, `P1-T3`
- **Target Directory / Files:** `infra/timer/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 INTERACTION_SPEC.md` (§5), `docs/v1 PRD.md` (§5.5 Edge Case 8).
- **Definition of Done:**
  - Android `ForegroundService` declaring `foregroundServiceType="specialUse"` (`FOREGROUND_SERVICE_SPECIAL_USE`), implementing all `TimerServiceController` commands & `TimerSnapshot` via `SystemClock.elapsedRealtime()` + persisted UTC reboot checkpoints.
  - Persistent notification showing live countdown + `+30s` and `Skip` action intents wired to the same `TimerServiceController`.
  - Media-channel audio chime (`AudioAttributes.USAGE_MEDIA`) + configurable vibrate pattern/intensity + `testAlertAudioHaptics()`; rest-timer-aware pause (`pendingPauseOnRestZero`).
  - Unit/Robolectric tests verifying DST/clock-shift immunity, reboot checkpoint recovery, and rest-timer-aware pause.

### `P2-T4` — Gemini AI API-Key-Only Unary JSON Client (`:infra:gemini`)
- **Dependencies:** `[GATE P0-REVIEW]`, `P1-T3`
- **Target Directory / Files:** `infra/gemini/**`
- **Required Context:** Always-Pass 4 docs.
- **Definition of Done:**
  - Implements `GeminiGateway` via OkHttp + `kotlinx.serialization` (`20s` timeout, cancellable, `x-goog-api-key` header only — NO OAuth).
  - `GeminiPayloadAnonymizer` strips all PII/raw logs/notes; strict post-response schema validator rejects malformed responses or branches outside `2–7` templates (`AppError.SCHEMA_INVALID`).
  - MockWebServer unit tests verifying timeout, cancellation, anonymization, schema rejection, and happy paths; optional opt-in live test reading root `secrets.properties` skipping via `assumeTrue` when unset.

### `P2-T5` — Unified Versioned Full-Data JSON Portability Gateway (`:infra:portability`)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `infra/portability/**`
- **Required Context:** Always-Pass 4 docs.
- **Definition of Done:**
  - Implements `DataFilePortabilityGateway` using Android Storage Access Framework (`ContentResolver` stream I/O on `DispatcherProvider.io`) for a single versioned full-data JSON file (`schemaVersion`, strictly excluding API credentials; NO Drive REST, NO WorkManager, NO CSV).
  - Implements `SchemaMigratorChain`: rejects `fileVersion > CURRENT_SCHEMA_VERSION` with `UNSUPPORTED_SCHEMA_VERSION`, runs sequential forward migrations for older versions, and validates JSON/referential integrity completely before returning `FullDataSnapshot`.
  - Robolectric unit tests verifying round-trip fidelity, API-key exclusion, corrupt JSON abort, newer-version rejection, and older-version forward migration.

### `P2-T6` — Dual-Format FitNotes Source Reader (`:infra:fitnotes`)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `infra/fitnotes/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 PRD.md` (§5.5 Edge Cases 5–6), `docs/v1 STRUCTURAL_UI_SPEC.md` (View 24).
- **Definition of Done:**
  - Implements `FitNotesSourceReader` reading BOTH native `.fitnotes` SQLite backups directly via Android `SQLiteDatabase` (no `SqliteReadOnlyReader`; reads `training_log`, `exercise`, `WorkoutTime`, `WorkoutComment`, `Comment`, `WorkoutGroup`/`WorkoutGroupExercise`, embedded bodyweight; explicitly counts & ignores `Measurement`/`MeasurementRecord` non-bodyweight tape rows) AND FitNotes Workout/Body Tracker CSV exports (ignoring non-bodyweight tape rows).
  - Checked-in Robolectric tests use **synthetic** SQLite & CSV fixtures only (zero real rows/names/dates from `training_data/`). Optional local-only test reading `training_data/*.fitnotes` skips via `assumeTrue(file.exists())`.

---

## Phase 3: Vertical UI Wave 1 (Core Logging & Hub) + Real-Stack Milestone `P3-M1`

*(UI tasks `P3-T1`–`P3-T5` depend ONLY on `[GATE P0-REVIEW]` and run in parallel against `:core:testing` fakes! Zero visual styling.)*

### `P3-T1` — Today Hub, Stale Draft Modal, Template Picker & Quick Bodyweight (Views 1–4)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `feature/today/src/main/kotlin/me/fru1t/gitgood/feature/today/{hub,stale,picker,bodyweight}/**`, `feature/today/src/test/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (§0, Views 1–4).
- **Definition of Done:**
  - **View 1:** Zero onboarding gate; triggers `RunLazyCatchUpUseCase` on foreground; displays Draft status, `Pending Lootbox`, Active Branch + `Next Expected`, Active Recovery & **Injury 14d check-in prompt banner** (routing to View 25 `focusCheckinWindowId`), Character/Nonagon/Body Map (muscle tap → `SubRegionOverlay(TODAY_HUB)`), Bodyweight, Pinned Charts (unpin/reorder), Contribution Graph + Rewinds link, Rollover banner.
  - **View 2:** Exact visibility of 4 Stale Draft actions by `logged`/`unlogged` counts.
  - **View 3:** Supports `preselectedTemplateId`, `0–10` Effort Slider, `Next Expected`, `Best Fit`, `Plan with AI/Local`, `Copy Commit` (View 21 picker), `Blank Slate`.
  - **View 4:** Supports create AND **edit mode (`editRecordId`)**, **missing-BW caller contexts** (Today, Character, Workout, Data Lab), `+20 XP` toast, `Bodyweight_eff` label, validation.
  - ViewModel & Robolectric Compose UI tests across all states.

### `P3-T2` — Active Workout Canvas, Footer Drawer, Back Dialog & Inline Entry/Attributes/Note (Views 5–7)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `feature/workout/src/main/kotlin/me/fru1t/gitgood/feature/workout/{canvas,footer,entry}/**`, `feature/workout/src/test/kotlin/me/fru1t/gitgood/feature/workout/{canvas,footer,entry}/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (Views 5–7), `docs/v1 INTERACTION_SPEC.md` (§1–§3).
- **Definition of Done:**
  - **View 5:** Headerless focus flow intercepting Back; requests **API 33+ `POST_NOTIFICATIONS` runtime permission** cleanly when starting/activating workout timers (degrading gracefully if denied); Completed vs Planned blocks; all gesture bindings (`150–200ms` hold on `[6]` complete/un-complete w/ no undo snackbar, short tap `[6]` custom entry, `~200ms` hold+slide reactive `L/R` split, swipe-left delete w/ 5s undo, swipe-right swap, drag reorder & superset riffle-merge/extract, **mandatory `⋮` overflow menu**); 1-tap Live Adjustment chips; quick RIR; `Jump to current set`; bottom escape links; reversible `DONE!` button.
  - **View 6:** Live `0–10` Effort Slider, Rest/Stopwatch controls (`-30s`/`+30s`/`Skip`/Start/Pause/Reset), rest-timer-aware Pause, Finish Early, Discard confirmation.
  - **View 7:** Sweaty-thumb numpad accepting `0` & `>30` reps, `L/R` split fields, `[W][D][F]`/`Finisher`/`RP` + `Cut Short` with manual `[F]` override, per-set note.
  - ViewModel & Robolectric Compose UI tests verifying `DONE!` reversibility, `⋮` parity, Back guard, and `0`/`>30` rep entry.

### `P3-T3` — Unified Exercise Bottom Scrim & Station Preset Sheet (Views 8–9)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `feature/workout/src/main/kotlin/me/fru1t/gitgood/feature/workout/{scrim,station}/**`, `feature/workout/src/test/kotlin/me/fru1t/gitgood/feature/workout/{scrim,station}/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (Views 8–9), `docs/v1 INTERACTION_SPEC.md` (§4).
- **Definition of Done:**
  - **View 8:** Superset single-exercise isolation, Draft-only Rest Timer pill, Station Badge trigger, inline Setup Notes, `Edit Exercise` (`isMidWorkout = true`), Quick-Add Pills, `250ms` debounced ghost `% Overload` (`∞` > 30), Pinned Tuple filter, `R ∈ [1, 30]` Projection Graph slot, tap-to-copy Multi-Day History, Rep-Max PR table, 1RM/Volume trend, Calibration Card, Version History.
  - **View 9:** Supports all 3 modes (`DRAFT_APPLY | LIBRARY_MANAGE | DEFAULT_PICK` returning `RESULT_SELECTED_STATION_SNAPSHOT`), saved presets CRUD, `Total|Per-Hand|Unilateral`, Pulley/Base/Increment/Unit, live $L_{\text{eff}}$ clamp-to-0 notice, optional Plate Calculator breakdown.
  - ViewModel & Robolectric Compose UI tests covering `250ms` debounce, Draft-only rest edit, and all 3 View 9 modes.

### `P3-T4` — Exercise Selector (Two-Path Discovery) & Smart Swap Flow (Views 10–11)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `feature/workout/src/main/kotlin/me/fru1t/gitgood/feature/workout/{selector,swap}/**`, `feature/workout/src/test/kotlin/me/fru1t/gitgood/feature/workout/{selector,swap}/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (Views 10–11).
- **Definition of Done:**
  - **View 10:** Two-Path Discovery (`100ms` typeahead + Muscle/Verb/Equipment chips), `Show Hidden` chip + hidden-match count empty state, row `⋮` Hide/Edit, `+ Add New Exercise` pre-seeded jump, and supports **all 5 caller modes** (`ACTIVE_WORKOUT | TEMPLATE_BUILDER [exposes Add Muscle Slot] | RETRO_LOGGER | AMEND_COMMIT | FITNOTES_MAP`) returning `RESULT_SELECTED_EXERCISE_ID` / `RESULT_SELECTED_MUSCLE_SLOT`.
  - **View 11:** Step 1 `% Overlap` ranked candidates + filter chips + Tier 1/2 previews; Step 2 mandatory scope selector (`This Set Only` vs `Remaining Sets`) + superset-inheritance indicator.
  - ViewModel & Robolectric Compose UI tests covering all 5 selector modes and both swap scopes.

### `P3-T5` — Post-Workout Debrief, Pending Lootbox Reveal & Calibration Diff Drawer (View 12)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `feature/debrief/src/main/kotlin/me/fru1t/gitgood/feature/debrief/**`, `feature/debrief/src/test/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (View 12).
- **Definition of Done:**
  - Handles `LIVE | PENDING_LOOTBOX | HISTORY_REPLAY` modes. Input phase (`PENDING_DEBRIEF`) persists RIR, 5-Tier Sentiment, Note, and conditional `"Update Workout Template"` immediately on edit; `Close Debrief / Continue` invokes `FinalizeSegmentUseCase` once atomically. Finalized phase shows frozen Diff, Loads, Cycle progress, Sub-Region shift, Same-Day Segment switcher, Bucket A/B Loot Chest + Level-Ups, Reveal/Skip (`MarkLootboxOpenedUseCase`), Calibration Diff Drawer, and `Amend Commit` link in History mode (zero Drive backup status UI).
  - ViewModel & Robolectric Compose UI tests verifying per-answer save, single-pass finalization, sole `0`-rep receipt, and read-only History replay.

### `P3-M1` — Incremental Integration Milestone: Core Loop on Real Stack (`:app`)
- **Dependencies:** `P0-T6`, `P2-T1a`, `P2-T1b`, `P2-T1c`, `P2-T2c`, `P2-T3`, `P3-T1`, `P3-T2`, `P3-T3`, `P3-T4`, `P3-T5`
- **Target Directory / Files:** `app/src/main/java/me/fru1t/gitgood/di/CoreLoopBindingsModule.kt`, `app/src/test/java/me/fru1t/gitgood/integration/CoreLoopIntegrationTest.kt`
- **Required Context:** Always-Pass 4 docs.
- **Definition of Done:**
  - Replaces `:core:testing` fakes for Today Hub, Active Workout, Debrief, Room Stores, `:engine:*`, `:core:domain`, and `:infra:timer` with real production Hilt bindings (leaving Wave 2 slices cleanly on fakes until Phase 5).
  - Robolectric integration test executes **Start Blank/Template → Complete Sets → Finish (`PENDING_DEBRIEF`, `0 XP`) → Simulated Relaunch (`RunLazyCatchUpUseCase`) → `Pending Lootbox` → Reveal (`lootboxOpened = true`) → Same-Day 2nd Segment Append** against real Room + Engines + `:core:domain`.

---

## Phase 4: Vertical UI Wave 2 (Planning, Analytics, History, Character, Library, Settings)

*(All 9 tasks depend ONLY on `[GATE P0-REVIEW]` — run in parallel against `:core:testing` fakes! Zero visual styling.)*

### `P4-T1` — Branches & Templates Hub + Manual Builders (Views 13–15)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `feature/branches/src/main/kotlin/me/fru1t/gitgood/feature/branches/{hub,builder}/**`, `feature/branches/src/test/kotlin/me/fru1t/gitgood/feature/branches/{hub,builder}/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (Views 13–15).
- **Definition of Done:**
  - Views 13–15: Active Branch/Cycle controls (`Skip`, `Reset Cycle`, `Activate/Deactivate`, `Duplicate/Delete`), Manual Template Builder (Exact Exercises + Muscle Slots via View 10 `TEMPLATE_BUILDER`, custom titles, reactive min–max validation, supersets, duration), Manual Branch Builder (`2–7` template guard, Focus overrides, live Nonagon + Sub-Region Balance preview + suggestions).
  - ViewModel & Robolectric Compose UI tests covering `2–7` bounds, min>max validation, and Reset Cycle.

### `P4-T2` — Competing Single-Workout Planner & AI Branch Architect (Views 16–17)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `feature/branches/src/main/kotlin/me/fru1t/gitgood/feature/branches/planner/**`, `feature/branches/src/test/kotlin/me/fru1t/gitgood/feature/branches/planner/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (Views 16–17).
- **Definition of Done:**
  - Views 16–17: Side-by-side Local Deterministic (`LOCAL_PLAN`) + async Gemini AI (`AI`, `Cancel`/`Retry`, graceful offline degradation), `Enabled Only | Full Catalog + Web`, Lock & `Reroll Unlocked`, refinement prompt, `Branch Skeleton | Complete Branch`, `2–7` stepper, privacy notice, `Open in Manual Branch Builder`, atomic `Save & Activate Branch`.
  - ViewModel & Robolectric Compose UI tests covering offline fallback, cancellation, lock preservation, and `SCHEMA_INVALID` banners.

### `P4-T3` — Data Lab Overview, Custom Chart Builder & Recovery Window Manager (Views 18, 20, 25)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `feature/datalab/src/main/kotlin/me/fru1t/gitgood/feature/datalab/{overview,charts,recovery}/**`, `feature/datalab/src/test/kotlin/me/fru1t/gitgood/feature/datalab/{overview,charts,recovery}/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (Views 18, 20, 25).
- **Definition of Done:**
  - View 18 (Nonagon, Dual-Layer Heatmap switcher, Contribution Graph + Rewinds, Pinned Charts, `N >= 10` Insights w/ dismiss), View 20 (`Single|Dual` axis max `2` series / `5` pinned, all 9 metrics, scope-metric validation, `150ms` debounce), View 25 (Deload `7d`, Injury multi-select + **14d check-in prompt & acknowledgement UI**, Vacation `7d` retro clamp & `≥42d` Layoff warning, read-only `Layoff Re-Entry`).
  - ViewModel & Robolectric Compose UI tests covering `7d` clamp, `42d` warning, Injury 14d check-in acknowledgement, and scope-metric validation.

### `P4-T4` — Muscle Group Deep-Dive, Per-Exercise Sub-Tab & Calibration Inspector (View 19)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `feature/datalab/src/main/kotlin/me/fru1t/gitgood/feature/datalab/deepdive/**`, `feature/datalab/src/test/kotlin/me/fru1t/gitgood/feature/datalab/deepdive/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (View 19).
- **Definition of Done:**
  - Muscle switcher, Hero Combination Chart controls + 1-tap `Overlay Bodyweight` (triggers View 4 if empty), `R ∈ [1, 30]` Decay Curve slot, Sub-Region Balance (`7d|42d|Season`) + `100%`-sum target editor & `Reset to Defaults`, Top 3 Reference Contenders, Rotation Mix, L/R Asymmetry, Density trend, Top Exercises Sub-Tabs + Search (`initialExerciseId` support), Calibration Inspector (Set/Clear Manual Reference Override).
  - ViewModel & Robolectric Compose UI tests verifying `100%` sum guard, Cold Start, and Manual Reference Override.

### `P4-T5` — Workout History Feed/Calendar, Commit Detail/`--amend` & Retroactive Logger (Views 21–23)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `feature/history/src/main/kotlin/me/fru1t/gitgood/feature/history/{feed,detail,retro}/**`, `feature/history/src/test/kotlin/me/fru1t/gitgood/feature/history/{feed,detail,retro}/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (Views 21–23).
- **Definition of Done:**
  - View 21: Keyset-paginated (`30`/page) Feed + Calendar toggle, filter chips, **`pickerMode` (`RESULT_PICKED_COMMIT_ID`)** & **`filterLocalDate`** entry params.
  - View 22: Multi-segment Commit display (per-segment debrief notes), `View Debrief / Replay Loot Chest`, `Copy to Today` (with active-Draft `Resume | Discard & Copy` conflict dialog), inline `git commit --amend` (`startInAmendMode`, View 10 `AMEND_COMMIT`, 0-set guard, Closed-Season notice), hard `Delete Commit` confirmation.
  - View 23: Past `localDate` (`initialLocalDate`, future blocked, Closed Season badge), optional Template load, View 10 `RETRO_LOGGER`, immediate-finalization save routing to View 22 (closed season) or View 12 (current season).
  - ViewModel & Robolectric Compose UI tests covering picker mode, 0-set amend guard, Closed-Season notice, and future-date rejection.

### `P4-T6` — FitNotes Dual-Format Import Wizard (View 24)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `feature/history/src/main/kotlin/me/fru1t/gitgood/feature/history/importwizard/**`, `feature/history/src/test/kotlin/me/fru1t/gitgood/feature/history/importwizard/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (View 24).
- **Definition of Done:**
  - 4-Step Wizard: (1) `.fitnotes` SQLite Backup OR Workout/Body CSV SAF picker showing parsed counts & ignored tape rows; (2) Exercise mapping (View 10 `FITNOTES_MAP` & View 29 pre-filled create) + Consolidation; (3) Dedup summary (disables `Start Import` if 100% duplicates) + editable `<65%` `[W]` toggles; (4) `Flow<ImportProgress>` (`Parsing → Deduplicating → Replaying → RebuildingCache → Completed`) w/ `Cancel` rollback + concise Import Summary Card.
  - ViewModel & Robolectric Compose UI tests covering all 4 steps, corrupt file diagnostics, 100%-duplicate guard, and cancel rollback.

### `P4-T7` — Character Sheet, Canonical Sub-Region Overlay & Quarterly Rewind (Views 26–27)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `feature/character/src/main/kotlin/me/fru1t/gitgood/feature/character/**`, `feature/character/src/test/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (Views 26–27).
- **Definition of Done:**
  - View 26: Athlete Hero Header, 9-Muscle Skill Grid, Bodyweight Log (`50`/page, add/edit via View 4, delete w/ confirmation), Achievements filters (localized SI labels), XP Ledger (`50`/page, Commit tap or deleted-audit label), Past Quarterly Rewinds list.
  - Canonical Sub-Region Overlay honoring `callerView` (`TODAY_HUB | CHARACTER_SHEET`) return navigation + `7d|42d|Season` + `Open Muscle Deep-Dive`.
  - View 27: Accepts `seasonId?`, season switcher, marks `rewind.viewed = true`, empty state prior to first closed quarter.
  - ViewModel & Robolectric Compose UI tests verifying `callerView` return, pagination, and Rewind `markViewed`.

### `P4-T8` — Exercise Library & Exercise Editor / Gemini AI Creator (Views 28–29)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `feature/library/src/main/kotlin/me/fru1t/gitgood/feature/library/**`, `feature/library/src/test/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (Views 28–29).
- **Definition of Done:**
  - View 28: Two-Path Discovery + `Show Hidden`, Bulk Visibility bar, Consolidation banner (`Ignore|Rename Mine|Batch-Rename Family`), Merge Confirmation Modal (disables confirm on incompatible Reactive metrics; calibration-reset warning on differing Anchor class), Delete guardrails (`>=1` commit blocked; `0` commits + referenced prompts template replacement), `Manage Station Presets` (View 9 `LIBRARY_MANAGE`).
  - View 29: Accepts `exerciseId?`, `seedName?`, `seedMuscleId?`, `isMidWorkout`, returns `RESULT_CREATED_EXERCISE_ID`; Gemini AI Assist (local enabled+hidden duplicate check + async `Auto-Fill` w/ offline fallback); Family list/create; Default Station pick (View 9 `DEFAULT_PICK`); conditional `Version Impact Banner`; Version History; strict form validation.
  - ViewModel & Robolectric Compose UI tests verifying Merge block, Delete guardrails, prefill/mid-workout modes, and Gemini offline degradation.

### `P4-T9` — Settings Screen: Preferences, Unified SAF Data File Export/Import & Gemini API Key (View 30)
- **Dependencies:** `[GATE P0-REVIEW]`
- **Target Directory / Files:** `feature/settings/src/main/kotlin/me/fru1t/gitgood/feature/settings/**`, `feature/settings/src/test/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 STRUCTURAL_UI_SPEC.md` (View 30).
- **Definition of Done:**
  - Root-level `Imperial ↔ Metric` toggle, Week-Start Day picker, Default Rest Timer + Media Audio/Vibrate controls + `Test Alert` (+ API 33+ `POST_NOTIFICATIONS` permission check/status), optional Age/Sex + `Clear`, Stick Figure Mode toggle.
  - **Gemini API Key Modal (API-Key-Only — NO Google Sign-In/OAuth):** Enter/Update API key (never shown plaintext after save) + `Test Connection` + `Remove API Key` + privacy disclosure.
  - **Unified Data Portability (NO Drive auto-backup, NO CSV export):** `Export All Data` (SAF file creation → versioned JSON + `lastExportAtUtc`), `Import / Restore Data File` (SAF file picker → inspect metadata + migration/unsupported-version validation → destructive Overwrite Confirmation Modal → atomic restore → restart at View 1), and `Import FitNotes (.fitnotes / CSV)` shortcut.
  - ViewModel & Robolectric Compose UI tests verifying API-key-only flow, overwrite confirmation guard, unsupported newer `schemaVersion` error, and unit toggle.

---

## Phase 5: Final `:app` Assembly & Manual Device QA Gate

*(No `:backtest` module — external JVM tuning app consumes `:core:model`, `:core:contracts`, `:engine:*`, and `:core:domain` directly.)*

### `P5-T1a` — `:app` Final Production Hilt DI Assembly & Release Hygiene
- **Dependencies:** `P3-M1`, `P2-T1d`, `P2-T4`, `P2-T5`, `P2-T6`, all Phase 4 tasks.
- **Target Directory / Files:** `app/src/main/java/me/fru1t/gitgood/di/**`
- **Required Context:** Always-Pass 4 docs.
- **Definition of Done:**
  - Swaps all remaining Wave 2 & Infra bindings (`:infra:gemini`, `:infra:portability`, `:infra:fitnotes`, `P2-T1d` UseCases) from `:core:testing` fakes to production Hilt implementations (retaining `:core:testing` strictly in test scopes).
  - Verifies release build configuration never embeds `secrets.properties` developer keys.
  - `./gradlew :checkModuleBoundaries` and `./gradlew :app:assembleDebug` pass with no errors and no new warnings in owned files.

### `P5-T1b` — `:app` Complete 30-View `NavHost`, Shared Modal Result Edges & Manifest Verification
- **Dependencies:** `P5-T1a`
- **Target Directory / Files:** `app/src/main/java/me/fru1t/gitgood/{MainActivity.kt,nav/**}`, `app/src/main/AndroidManifest.xml`, `app/src/test/java/me/fru1t/gitgood/nav/**`
- **Required Context:** Always-Pass 4 docs + `docs/v1 impl API_CONTRACTS.md` (§6).
- **Definition of Done:**
  - Wires every `@Serializable NavRoute` across all 30 Views & shared modal edges (`TemplatePicker(preselectedTemplateId)`, `QuickBodyweightModal(editRecordId, callerContext)`, `SubRegionOverlay(callerView)`, `ExerciseSelector(5 modes)`, `StationPresetSheet(3 modes)`, `ExerciseEditor(prefill/midWorkout)`, `WorkoutHistory(pickerMode/filterLocalDate)`, `QuarterlyRewind(seasonId)`, `RecoveryWindowManager(focusCheckinWindowId)`) and every `SavedStateHandle` modal result key.
  - Declares manifest permissions (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `INTERNET`, `VIBRATE`) and Timer Foreground Service (`foregroundServiceType="specialUse"`), plus lifecycle observer triggering `RunLazyCatchUpUseCase` on app foreground.
  - `./gradlew :checkModuleBoundaries`, `./gradlew testDebugUnitTest`, and `./gradlew :app:assembleDebug` pass across ALL modules with **no errors and no new warnings in owned files**.

### `P5-M1` — *(Manual Gate — Not Automated)* Device / Emulator End-to-End QA Checklist
- **Dependencies:** `P5-T1b`
- **Owner:** Manual device/emulator verification performed later by Kodlee (excluded from automated orchestrator phase gates).
- **Checklist:**
  1. First launch (zero onboarding) → Active Workout → `POST_NOTIFICATIONS` prompt → Foreground Timer notification (`+30s`/`Skip`) across screen lock & reboot checkpoint.
  2. Force-kill process while `PENDING_DEBRIEF` → relaunch triggers `RunLazyCatchUpUseCase` → `Pending Lootbox` appears on Today Hub → reveal sets `lootboxOpened = true`.
  3. Same-day same-timezone 2nd workout appends `CommitSegment` with delta-XP; `git commit --amend` & Hard Delete sync Levels downward.
  4. Real `Export All Data` via Android SAF to local storage & Google Drive provider → wipe app data → `Import / Restore Data File` verifies full lossless overwrite restore (excluding API key).
  5. Local FitNotes import test (manual or local-only `assumeTrue` test against `training_data/*.fitnotes`) + optional live Gemini API-key test.
