> [!WARNING]
> **HISTORICAL / ARCHIVED v1 SPEC — DO NOT USE AS CURRENT SOURCE OF TRUTH.**
> Superseded by live code and active docs: [CODEBASE_MAP.md](../CODEBASE_MAP.md) · [DECISIONS.md](../DECISIONS.md) · [UI_CONTRACTS.md](../UI_CONTRACTS.md) · [DESIGN_TOKENS.md](../../design-prototype/DESIGN_TOKENS.md).

# Git Good — Technical Architecture (`v1 impl ARCHITECTURE.md`)

> **Stack:** Android (`minSdk 28`, `compileSdk`/`targetSdk 36`, AGP `9.2.1` built-in Kotlin, Gradle `9.4.1`, Java `11` across all modules) · Kotlin · Jetpack Compose · Dagger/Hilt · Google-Recommended MVVM (UI → Domain → Data) · Room SQLite · Preferences DataStore + Tink AEAD (Keystore)  
> **Base Package / Namespace:** `me.fru1t.gitgood` (existing Android Studio root project `"Git Good"`, sub-modules `me.fru1t.gitgood.<layer>.<module>`)  
> **Scope:** 100% offline-first single-user Android client; optional API-key-only Gemini AI; unified versioned JSON export/import via Android SAF. Structural architecture, module boundaries, and state patterns only (zero visual styling).

---

## 1. High-Level System Architecture (Google-Recommended MVVM)

```mermaid
flowchart TD
    APP[":app (Hilt Graph, NavHost, MainActivity, Permissions)"]

    subgraph UI["UI Layer — Vertical Feature Slices (:feature:*)"]
        F1[":feature:today"]
        F2[":feature:workout"]
        F3[":feature:debrief"]
        F4[":feature:branches"]
        F5[":feature:datalab"]
        F6[":feature:history"]
        F7[":feature:character"]
        F8[":feature:library"]
        F9[":feature:settings"]
    end

    subgraph CORE["Shared Core & Contracts"]
        CU[":core:ui-common (Structural Compose Primitives)"]
        CC[":core:contracts (Store Ports, UseCase/Engine/Gateway Interfaces, TransactionRunner, NavRoutes)"]
        CM[":core:model (Pure JVM: Domain Types, Taxonomy, XpEconomyConfig)"]
    end

    subgraph DOMAIN["Domain Layer & Pure Math Engines (Pure Kotlin/JVM — Consumable Externally)"]
        CD[":core:domain (UseCases, Branch Cycle SM, Draft Transforms, Insights Miner)"]
        EC[":engine:capacity"]
        EP[":engine:prediction"]
        EK[":engine:calibration"]
        EX[":engine:xp"]
    end

    subgraph DATA["Data & Platform Layer (Persistence & Android Infra — Zero Business Math)"]
        DB[":core:database (Room DB, DAOs, Store Impls, RoomTransactionRunner, Seed Catalog)"]
        PR[":core:prefs (Preferences DataStore + Tink AEAD Keystore Vault)"]
        IT[":infra:timer (Foreground Service specialUse, Monotonic Clock, Media Audio/Haptics)"]
        IG[":infra:gemini (OkHttp Unary JSON Client, API-Key Only, Anonymizer)"]
        IP[":infra:portability (SAF Versioned Full-Data JSON Export/Import & Schema Migrator)"]
        IF[":infra:fitnotes (Android SQLite + CSV FitNotes Reader)"]
    end

    CT[":core:testing (Pure JVM: In-Memory Fakes for Feature Tests & Debug Walking Skeleton)"]

    APP --> UI & DOMAIN & DATA & CORE
    UI --> CU & CC & CM
    CU --> CC & CM
    CC --> CM
    CD --> EC & EP & EK & EX & CC & CM
    EC & EP & EK & EX --> CC & CM
    DB & PR & IT & IG & IP & IF --> CC & CM
    CT -. test / debug .-> CD & EC & EP & EK & EX & CC & CM
```

### Layer Responsibilities
- **UI Layer (`:feature:*`):** Stateless Compose `Screen` → `@HiltViewModel` (UDF: `UiEvent` in, `StateFlow<UiState>` + `SharedFlow<UiEffect>` out). ViewModels inject **only** `:core:contracts` interfaces — simple reads/CRUD call Repository/Store ports directly; multi-repo or engine-backed operations call `*UseCase` interfaces.
- **Domain Layer (`:core:domain`, pure JVM):** Implements `*UseCase` interfaces (`StartDraft`, `CompleteSet`, `MutateDraft`, `ApplySwap`, `FinishWorkout`, `FinalizeSegment`, `RunLazyCatchUp`, `AmendCommit`, `DeleteCommit`, `LogRetroWorkout`, `RecomputeDerivedCache`, `ImportFitNotes`, `ExportDataFile`, `ImportDataFile`, `LogBodyweight`, `ManageBranchCycle`, `ManageExercise`, `AnalyticsQuery`) plus pure state machines & transforms (Branch Cycle SM, superset riffle-merge, completed-row resequencing, auto-failure inference, Insights miner). Composes pure `:engine:*` functions + `:core:contracts` Store ports inside `TransactionRunner.inTransaction { ... }`.
- **Pure Math Engines (`:engine:*`, pure JVM):** Stateless pure functions (`Capacity`, `Prediction`, `Calibration`, `XP`). Zero persistence, zero Android SDK, zero side effects.
- **Data & Platform Layer (`:core:database`, `:core:prefs`, `:infra:*`):** Persistence, Room `TransactionRunner`, DataStore/Tink, and Android I/O only. **Zero business math** (no riffle-merge, auto-failure, or insights mining in `:core:database`). `:infra:fitnotes` and `:infra:portability` parse/serialize external files and delegate domain writes to `:core:domain` UseCases.

---

## 2. Repository & Vertical Slice Layout

```text
git-good/
├── build-logic/             # Convention plugins: gitgood.jvm.library, gitgood.android.library, gitgood.android.feature + dependency boundary check task
├── app/                     # @HiltAndroidApp, MainActivity, NavHost assembly, DI @Binds, permissions
├── core/
│   ├── model/               # Pure JVM (Java 11): canonical entities, enums, SI math, XpEconomyConfig
│   ├── contracts/           # Pure JVM (Java 11): Store ports, UseCase/Engine/Gateway interfaces, TransactionRunner, @Serializable NavRoutes, AppResult
│   ├── domain/              # Pure JVM (Java 11): UseCase impls, Cycle SM, Draft transforms, Insights miner
│   ├── testing/             # Pure JVM (Java 11): In-memory Store fakes, FakeClock, FakeDispatchers, FakeTimerController, synthetic builders
│   ├── ui-common/           # Android Compose: structural chrome, numpad, scrim host, empty/error shells, ⋮ fallback menu
│   ├── database/            # Android Room: entities, DAOs, Store impls, RoomTransactionRunner, schema exports, curated ~200-250 seed JSON
│   └── prefs/               # Android Preferences DataStore + Tink AEAD (Keystore-backed) API key vault
├── engine/
│   ├── capacity/            # Pure JVM (Java 11): Set Stimulus, 42d/7d EWMAs, Freshness, Neglect, Nonagon, Sub-Region, Recovery precedence
│   ├── prediction/          # Pure JVM (Java 11): A(R) curve, Tiers 0–2, Live Adjustment, Swap candidate scoring, Local Planner
│   ├── calibration/         # Pure JVM (Java 11): EMA s_{e,m}/k_e, ±15%/±5% clamp, R>30 filter, 13w +2 Reference rescale
│   └── xp/                  # Pure JVM (Java 11): Buckets A/B, M_cap, multipliers, same-day delta-XP, 4 level tracks, Streak, Rewind
├── infra/
│   ├── timer/               # Foreground Service (specialUse), monotonic elapsedRealtime + UTC checkpoints, Media audio/vibrate, Notification +30s/Skip
│   ├── gemini/              # OkHttp + kotlinx.serialization unary JSON client (20s timeout, API-key-only), anonymizer, schema validators
│   ├── portability/         # SAF full-data versioned JSON reader/writer + forward schema migrator
│   └── fitnotes/            # Android SQLite + CSV FitNotes parser & source reader (tested via Robolectric w/ synthetic fixtures)
└── feature/
    ├── today/               # Views 1–4: Today Hub, Stale Draft, Template Picker, Quick Bodyweight
    ├── workout/             # Views 5–11 (sub-packages: canvas/, footer/, entry/, scrim/, station/, selector/, swap/)
    ├── debrief/             # View 12: Post-Workout Debrief, Loot Chest reveal, Calibration Diff Drawer
    ├── branches/            # Views 13–17 (sub-packages: hub/, builder/, planner/)
    ├── datalab/             # Views 18, 19, 20, 25 (sub-packages: overview/, deepdive/, charts/, recovery/)
    ├── history/             # Views 21–24 (sub-packages: feed/, detail/, retro/, importwizard/)
    ├── character/           # Views 26–27: Character Sheet, Canonical Sub-Region Overlay, Quarterly Rewind
    ├── library/             # Views 28–29: Exercise Library (Bulk/Consolidate/Merge), Exercise Editor/AI
    └── settings/            # View 30: Settings, Units, Audio/Haptics, Age/Sex, Export/Import Data File, Gemini API Key
```

---

## 3. Strict Dependency & Import Boundaries (Mechanically Enforced)

Convention plugins in `build-logic/` and a custom Gradle `:checkModuleBoundaries` task enforce these rules at build time:

| Module Group | Allowed Dependencies | Forbidden Dependencies |
| :--- | :--- | :--- |
| `:core:model` | Kotlin stdlib, `java.time`, `kotlinx-serialization` | Android SDK, Room, Compose, Hilt, any project module |
| `:core:contracts` | `:core:model`, `kotlinx-coroutines-core`, `kotlinx-serialization` | Android SDK, Room, Compose, `:engine:*`, `:core:domain`, `:infra:*`, `:feature:*` |
| `:engine:*` | `:core:model`, `:core:contracts`, `kotlinx-coroutines-core`, `javax.inject` | Android SDK (`android.*`), Room, Compose, `:core:domain`, `:infra:*`, `:feature:*` |
| `:core:domain` | `:core:model`, `:core:contracts`, `:engine:*`, `kotlinx-coroutines-core`, `javax.inject` | Android SDK (`android.*`), Room, Compose, `:core:database`, `:infra:*`, `:feature:*` |
| `:core:testing` | `:core:model`, `:core:contracts`, `:core:domain`, `:engine:*`, `kotlinx-coroutines-test` | Android SDK, Room, Compose, `:feature:*`, `:infra:*` |
| `:core:ui-common` | `:core:model`, `:core:contracts`, Compose structural libs | `:core:database`, `:core:domain`, `:engine:*`, `:infra:*`, `:feature:*` |
| `:core:database`, `:core:prefs`, `:infra:*` | `:core:model`, `:core:contracts`, `javax.inject`/Hilt | **`:engine:*`**, **`:core:domain`**, `:feature:*`, sibling `:infra:*` |
| `:feature:*` | `:core:model`, `:core:contracts`, `:core:ui-common`, Compose, Hilt (`:core:testing` in `testImplementation`) | **Any sibling `:feature:*`**, `:core:database`, `:core:prefs`, `:core:domain`, `:engine:*`, `:infra:*` |
| `:app` | All modules (DI `@Binds`/`@Provides` wiring, `NavHost`, permissions) | Business math or screen UI logic |

- **External Library Portability Hard Requirement:** `:core:model`, `:core:contracts`, `:engine:*`, and `:core:domain` MUST remain 100% pure Kotlin/JVM targeting **Java 11** (`org.jetbrains.kotlin.jvm`, zero `android.*` imports) so an external JVM tuning/backtesting app can consume them directly.
- **AGP 9.2.1 Rule:** Android modules use AGP 9.2.1's built-in Kotlin support and MUST NOT apply `org.jetbrains.kotlin.android`.
- **Cross-Feature Navigation:** Features never import other features. All transitions (including shared modals) dispatch `@Serializable NavRoute`s defined in `:core:contracts` via `AppNavigator` / hoisted callbacks wired in `:app`, passing modal results via `SavedStateHandle` keys declared in `:core:contracts`.

---

## 4. File Size Guidelines & MVVM State Management

- **Soft Cap:** `250–300` lines per `.kt` file. Per-view decomposition: `*Contract.kt` (`@Immutable UiState`, sealed `UiEvent`, sealed `UiEffect`), `*ViewModel.kt` (`@HiltViewModel`), `*Screen.kt` (stateless Compose), `*Components.kt`, `*UiMapper.kt`.
- **Shared Module Files:** `build.gradle.kts`, each `:feature:*` module's single `FeatureNavGraph.kt`, and its DI stub are pre-created in `P0-T1`; parallel sub-tasks own strictly isolated sub-packages.
- **Concurrency & Time:** Inject `DispatcherProvider` (`main`, `io`, `default`) and `ClockProvider` from `:core:contracts`—never hardcode `Dispatchers.IO` or `System.currentTimeMillis()`. `RunLazyCatchUpUseCase` enforces single-flight execution via a `Mutex` with a fast idempotent no-op path.
- **Finalization Order Invariant:** Inside `FinalizeSegmentUseCase`, **Set Stimulus ALWAYS uses the pre-finalization calibration snapshot** (strictly before Calibration Engine updates `s_{e,m}` and `k_e`).
- **Structural-Only UI Rule:** Feature composables implement structure, state branches (`Loading | Empty | Error | Success`), `Modifier.testTag`, routing, and mandatory `⋮` row overflow menus—zero visual styling tokens.
