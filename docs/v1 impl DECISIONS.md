# Git Good — Architecture Decision Records (`v1 impl DECISIONS.md`)

> **Policy:** Append-only log. Sub-agents MUST NOT reverse or "helpfully" rewrite these decisions without an explicit superseding ADR approved by Kodlee. Implementor agents treat `docs/v1 *.md` specs as read-only and use the TL;DR below as their quick reference.

---

## TL;DR — Quick Reference for Implementor Sub-Agents

- **Architecture:** Google-recommended MVVM (`Screen → ViewModel → UseCase [:core:domain] → Pure Engines [:engine:*] & Store Ports [:core:database/:core:prefs/:infra:*]`). Simple CRUD/reads may go `ViewModel → Store/Repo port` directly. All interfaces live in `:core:contracts`; all Fakes live in `:core:testing`.
- **Hard Boundaries:** Features NEVER import sibling features, `:core:database`, `:core:domain`, `:engine:*`, or `:infra:*`. Data/infra modules NEVER import `:engine:*` or `:core:domain` (zero business math in `:core:database`). Enforced by `build-logic/` + `:checkModuleBoundaries`.
- **Pure JVM Core (Java 11):** `:core:model`, `:core:contracts`, `:engine:*`, `:core:domain`, and `:core:testing` have **zero `android.*` imports** (`javax.inject` allowed) so an external tuning app can consume them directly. Android modules use AGP `9.2.1` built-in Kotlin (NO `kotlin.android` plugin).
- **Offline-First & v1 Scope Cuts:**
  - **No Drive auto-backup, no Drive OAuth, no WorkManager sync, no flat CSV export.** Replaced by **one versioned full-data JSON file** via Android SAF system file picker (`Export All Data` / `Import & Restore Overwrite`, migrating older `schemaVersion`s forward and rejecting unsupported newer versions).
  - **Gemini is API-key-only** (Tink AEAD backed by Android Keystore — NO `EncryptedSharedPreferences`, NO Google Sign-In/OAuth). Dev keys live in gitignored `secrets.properties` (never embedded in release builds).
  - **No `:backtest` module** and no in-repo pacing/MAE gates. FitNotes importer stays (Android SQLite + CSV in `:infra:fitnotes`, no `SqliteReadOnlyReader`). Real `training_data/*.fitnotes` files are gitignored PII: checked-in tests MUST use **synthetic fixtures only**.
  - **Instrumented device tests** are a manual QA gate; automated tests run on JVM + Robolectric.
- **Core Domain Invariants:**
  - Finish workout → persists raw `PENDING_DEBRIEF` (`0 XP`); Debrief inputs save immediately; **single atomic finalization** runs once on Debrief close (or `Mutex`-guarded Lazy Catch-Up after crash, or before starting a new workout) via `TransactionRunner`. Set Stimulus uses **pre-finalization calibration**. `lootboxOpened` tracks animation viewing only.
  - Same-day same-timezone appends `CommitSegment` (cross-timezone = new `Commit`); Per-Day XP Aggregation awards delta-XP; Crit caps are per `local_date`.
  - Immutable `local_date` + canonical SI (`kg`, `m`, `s`, `0.25 kg` PR epsilon). Ledger is append-only with `countsTowardSeasonal` so Closed-Season amends/imports touch Lifetime XP/Levels ONLY; Levels sync downward on Amend/Hard Delete.
  - Structural Compose UI only (no styling tokens) + mandatory `⋮` overflow fallback for every swipe/hold row gesture.

---

### ADR-001: Google-Recommended MVVM Multi-Module Slices + `:core:domain` + `:core:testing`
- **Decision:** Separate UI (`:feature:*`), Domain UseCases (`:core:domain`), Stateless Math Engines (`:engine:*`), Data/Platform (`:core:database`, `:core:prefs`, `:infra:*`), Shared Interfaces (`:core:contracts`), and In-Memory Fakes (`:core:testing`), enforced via `build-logic/` convention plugins and `:checkModuleBoundaries`.
- **Why:** Solves engine↔persistence coordination cleanly via UseCases + `TransactionRunner`, guarantees zero merge conflicts across parallel vertical-slice sub-agents, keeps `:core:database` free of business math, and lets UI slices compile & run against `:core:testing` fakes before Room finishes.

### ADR-002: Pure JVM Core/Engines/Domain (Java 11, `javax.inject`) — No `:backtest` Module
- **Decision:** Keep `:core:model`, `:core:contracts`, `:engine:*`, and `:core:domain` strictly pure Kotlin/JVM targeting Java 11 (matching Android) with `javax.inject` constructors allowed. Remove the in-repo `:backtest` module and `SqliteReadOnlyReader` abstraction (`:infra:fitnotes` reads Android SQLite directly).
- **Why:** Enables millisecond JVM tests and allows Kodlee's future external tuning/backtesting app to consume the exact production engines & domain layer directly as plain Kotlin/JVM libraries without Android SDK baggage.

### ADR-003: Single-Pass Atomic Debrief Finalization + Single-Flight `Mutex` Lazy Catch-Up
- **Decision:** Finishing a live workout writes raw `CommitSegment` (`finalizationStatus = PENDING_DEBRIEF, lootboxOpened = false`, `0 XP`); each Debrief input saves immediately; `FinalizeSegmentUseCase` executes **once atomically** inside `TransactionRunner` on intentional Debrief close, on next app open via `RunLazyCatchUpUseCase` (strictly ordered before daily/weekly/quarterly rollovers), or before starting a new workout. **Set Stimulus uses the pre-finalization calibration snapshot** (before Calibration Engine updates `s_{e,m}`, `k_e`). `RunLazyCatchUpUseCase` uses a `Mutex` for single-flight idempotency.
- **Why:** Prevents losing workouts on crash without double-awarding XP, eliminates calibration-order race bugs, and prevents concurrent catch-up calls (lifecycle + Today VM + analytics) from double-rolling days/weeks/quarters.

### ADR-004: Same-Day Same-Timezone `CommitSegment` Append + Per-Day XP Delta Aggregation
- **Decision:** Finishing another workout on the same `(localDate, utcOffsetMinutes, ianaZoneId)` appends a `CommitSegment` to that `Commit`; different timezone on same `localDate` creates a new `Commit`. Both share Per-Day XP Aggregation (`delta-XP`) and per-`localDate` Crit caps (day systemic baseline = sum of distinct Templates finalized that day, or `max` if identical Template repeated), while Template Completion evaluates per segment.
- **Why:** Ensures split same-day workouts match a single combined session's XP without penalizing multi-session days or timezone travel.

### ADR-005: Materialized Derived-Metrics Cache with Forward Coroutine Recomputation
- **Decision:** Persist `DerivedDailySnapshot` (42d `C_m`, 7d `A_m`, Freshness, Neglect, daily systemic/XP projections) and split calibration tables (`ExerciseCalibration`, `ExerciseMuscleScale`, `MuscleStrengthIndex`) in Room, recomputing deterministically forward from the earliest mutated `localDate` via `RecomputeDerivedCacheUseCase` running on `DispatcherProvider.default` (not WorkManager). Compute view-time normalized Data Lab charts asynchronously on `DispatcherProvider.default`.
- **Why:** Keeps Today Hub / Calendar / Contribution Graph loads `<100ms` across multi-year history while staying deterministic and lightweight.

### ADR-006: Immutable `local_date` + Canonical SI Storage (`0.25 kg` PR Epsilon)
- **Decision:** Persist `timestampUtc`, `utcOffsetMinutes`, `ianaZoneId`, and immutable `localDate` on all Commits and Bodyweight records; key all gameplay off `localDate`. Store and compare loads/distances in canonical SI (`kg`, `m`, `s`) with `0.25 kg` (`0.5 lb`) PR epsilon.
- **Why:** Timezone travel never shifts history or breaks streaks, and `lb ↔ kg` toggling never manufactures fake PRs or double-awards SI achievements.

### ADR-007: Centralized `XpEconomyConfig` & Append-Only Ledger (`countsTowardSeasonal`)
- **Decision:** Mirror every constant from `docs/v1 XP_ECONOMY.md` (including §7 addendum defaults) in one immutable `XpEconomyConfig` in `:core:model`. Store XP in append-only `LedgerEntry` rows carrying `countsTowardSeasonal: Boolean` and derive Seasonal/Lifetime Levels strictly from ledger sums (including downward drops on Amend/Hard Delete). Apply `M_cap(r)` in a single pass with marginal-only taper above `r = 1.50`.
- **Why:** Enables clean Closed-Season Lifetime-only amends/imports without distorting closed Seasonal sums, provides auditable accounting, and prevents XP farming.

### ADR-008: Foreground Timer Service (`specialUse`), Monotonic Clock & `POST_NOTIFICATIONS`
- **Decision:** Run Active Workout elapsed timer, Rest Timer (firing after every working set including supersets, never on `[W]` Warmups), and Stopwatch inside an Android Foreground Service with `foregroundServiceType="specialUse"` (`FOREGROUND_SERVICE_SPECIAL_USE`) driven by `SystemClock.elapsedRealtime()` + persisted UTC reboot checkpoints. Bind persistent Notification actions (`+30s`, `Skip`) and `View 6` Footer Drawer to the single `TimerServiceController`. Request API 33+ `POST_NOTIFICATIONS` permission cleanly when starting a workout or configuring alerts.
- **Why:** Satisfies targetSdk 34–36 FGS rules (unlike `shortService` 3-min cap or sensor-gated `health`), survives lock/DST/reboot, and keeps notification & UI state unified.

### ADR-009: Gemini AI — API-Key-Only, Unary Structured JSON (`20s` Timeout, OkHttp)
- **Decision:** Support **API-key-only** authentication for Gemini in v1.0 (no Google Sign-In/OAuth). Store user API keys encrypted via **Tink AEAD backed by Android Keystore** inside Preferences DataStore (`:core:prefs`). Developer test keys live in gitignored root `secrets.properties` (with committed `secrets.properties.example`), never embedded in release builds; opt-in live tests skip when unset. Use unary HTTPS structured JSON (`20s` timeout, cancellable) via OkHttp + `kotlinx.serialization`, passed through `GeminiPayloadAnonymizer` and strict post-response schema validation.
- **Why:** Eliminates GCP OAuth / SHA-1 setup friction in v1, guarantees valid structured payloads, protects privacy, and degrades gracefully offline while keeping the Local Deterministic Planner 100% functional.

### ADR-010 *(Superseded)*: Unified Versioned Full-Data JSON Export & Import via Android SAF
- **Decision:** Remove automatic Google Drive cloud sync, Drive OAuth, WorkManager backup jobs, `CONFLICT_PAUSED`, and separate flat CSV export. Replace them with **Export All Data** (one versioned full-data JSON file with `schemaVersion`, strictly excluding API keys, written through Android Storage Access Framework — natively supporting local storage, Drive, etc.) and **Import / Restore Data File** (overwrite-only restore validating schema & integrity fully before touching Room, rejecting unsupported newer `schemaVersion`s, migrating older `schemaVersion`s forward, stopping Draft/Timer, replacing DB, rebuilding derived cache).
- **Why:** Eliminates fragile OAuth/conflict infrastructure while preserving full user data portability and Drive compatibility natively through Android's system file picker.

### ADR-011: Exercise Versioning, Calibration Carry-Over & Merge Guardrails
- **Decision:** Only structural edits (`majorSubregionRatios`, `measurementProfile`, `familyId`, `systemicCostFactor`) on exercises with `>= 1` commit create a new immutable `ExerciseVersion` (mid-workout edits apply to future/unlogged sets only). Calibration carries over on ratio/cost bumps and resets on incompatible Anchor unit class or Family changes. Deleting an exercise with `>= 1` commit is forbidden; merging exercises with incompatible Reactive metrics is hard-blocked.
- **Why:** Preserves historical stimulus/curve integrity while preventing corrupted cross-dimension merges.

### ADR-012: Hard-Delete Commits with Reversing Deltas & Closed-Season / Prior-Cycle Guards
- **Decision:** `Delete Commit` hard-deletes `Commit` and child rows while appending reversing `LedgerEntry` deltas (keeping `LedgerEntry` audit refs non-cascaded and `PredictionTelemetry.commitSetId` `ON DELETE SET NULL`). Amending or retro-logging in a Closed Season marks deltas `countsTowardSeasonal = false` (Lifetime XP/Level & derived charts only; immutable `QuarterlyRewindSnapshot` untouched). Retro-logging prior to `activeCycle.startedLocalDate` never mutates the active Cycle.
- **Why:** Balances true deletion with append-only accounting integrity and historical season/cycle immutability.

### ADR-013: Atomic FitNotes Dual-Format Import (Synthetic Checked-In Tests) & Tink Keystore
- **Decision:** Execute `.fitnotes` Android SQLite and CSV imports inside one atomic `TransactionRunner` transaction streaming `ImportProgress` (`PARSING → DEDUPLICATING → REPLAYING → REBUILDING_CACHE → COMPLETED`), ignoring non-bodyweight tape measurements and rolling back completely on cancel/error. Real `training_data/*.fitnotes` files remain gitignored PII; checked-in tests MUST use **synthetic fixtures only** (optional local-only tests skip via `assumeTrue` when absent). Use **Tink AEAD + Keystore** (never deprecated `EncryptedSharedPreferences`) and **Preferences DataStore** (never Proto DataStore).
- **Why:** Prevents partial imports on crash, keeps personal data out of git, and avoids deprecated Android crypto APIs.

### ADR-014: Structural-First Compose UI & Mandatory `⋮` Accessibility Fallbacks
- **Decision:** Keep v1 UI implementation strictly structural (semantic hierarchy, `Loading|Empty|Error|Success` branches, routing, `Modifier.testTag`, zero design-system styling tokens) and expose every swipe/press-and-hold row action inside a visible `⋮` row overflow menu alongside primary gestures.
- **Why:** Decouples architectural correctness from visual polish and prevents Android edge-back gesture traps.

### ADR-015: HTTP Client & Automated Test Infrastructure
- **Decision:** Use **OkHttp + `kotlinx.serialization`** (+ `MockWebServer` for unit tests) in `:infra:gemini`. Run Room DAO/Store tests and Compose UI feature tests on the JVM via **Robolectric** (pinned in `build-logic/` convention plugin to the latest Robolectric-verified SDK, e.g. `@Config(sdk = [35])` if SDK 36 is not yet supported by Robolectric). Treat Android device/emulator instrumented E2E tests as a **manual QA gate** outside automated phase checks.
- **Why:** Gives every sub-agent one consistent HTTP and test stack with zero emulator requirement during parallel automated implementation.

### ADR-016: View 5 Gesture-First Canvas & Effort=10 Failure Band *(Supersedes ADR-014 for Active Workout)*
- **Decision:** Remove visible `⋮` overflow menus from View 5 (`ActiveWorkout`) exercise section headers and set rows (`ActiveWorkoutSectionHeader`, `ActiveWorkoutSetRow`, `CompletedWorkoutSetRow`) in favor of inline/gesture parity with `design-prototype/index.html`: stationary press-and-hold drag-to-reorder for collapsed exercise sections and intra-exercise incomplete set rows, swipe-left-only delete on incomplete set rows, auto-detected interleaved supersets (dropping manual `Merge Superset` UI), and auto-defaulting `isUnilateralSplit = true` for `LoadMode.UNILATERAL` exercises. Retain Compose `semantics { customActions }` on headers and set rows for full TalkBack accessibility coverage. Additionally, allow the View 5/6 `CompactEffortStrip` discrete `0..10` slider to render a red shaking `"To Failure"` intensity band and summary readout at step `10` (UI feedback only; engine overload math and `[F]` set-flag state remain unchanged).
- **Why:** Eliminates visual clutter on high-density workout cards to match the Obsidian Forge prototype while preserving TalkBack accessibility and deterministic calibration/effort math.

### ADR-017: View 8 Gesture/Modal Parity, Commit XP Monotonicity & Single-Use Debrief
- **Decision:**
  1. **View 8 (`ExerciseBottomScrim`) parity with View 5 (extending ADR-016):** Remove visible `⋮` overflow menus from View 8 today-set rows (`ExerciseScrimTodaySetRow`) in favor of shared `ActiveWorkout`-style set cards (`WorkoutSetMetricPair`, `SetAttributePills`, `HoldFillButton`, inline Note & Delete) delegating edits to View 7 modals (`SetMetricEditorModal`, `SetAttributesPopover`, `SetNoteModal`) and retaining TalkBack `semantics { customActions }` (while keeping History-tab `⋮` overflow menus for copy-to-today). Replace header `Done` + `"💤 Ns"` pill with `"Swipe down to save"`, top-right `Replace` → `NavRoute.SmartSwap(defaultSameFamilyOnly = true)`, and `BackHandler` close-and-save flushing uncommitted setup notes and rest timer input.
  2. **Strict non-negative `COMMIT` XP monotonicity:** In `DayDeltaAggregator`, floor `LedgerSourceType.COMMIT` Bucket A and repeatable Bucket B deltas at `>= 0` (alongside `weekStartDay`-respecting `isFirstCommitOfWeek`, monotonic day session feedback/multi-muscle aggregation, and separated `_b_cycle_` one-time cycle bonus entries), preserving signed `AMEND_DELTA` reversals solely for Amend-down / Hard-Delete per ADR-007 and ADR-012.
  3. **Single-use Post-Workout Debrief:** Remove `DebriefLaunchMode.HISTORY_REPLAY` across `:core:contracts`, `:feature:debrief`, and `:feature:history`; `CommitDetail` serves as the read-only post-reward workout overview with bottom-mounted management actions (`Amend Commit`, `Delete Commit`).
- **Why:** Unifies Views 5, 8, and 22 on shared Obsidian Forge set primitives, eliminates surprise negative XP on multi-segment workout days without weakening Amend/Delete accounting, and keeps Post-Workout Debrief strictly a 1-time lootbox experience.
