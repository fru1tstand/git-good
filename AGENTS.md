# Git Good — Project Ground Rules (`AGENTS.md`)

Git Good is a single-user, offline-first Android fitness tracker (`me.fru1t.gitgood`) built with Kotlin, Jetpack Compose, Dagger/Hilt, Google-recommended MVVM (`UI → Domain → Data`), Room SQLite, and Preferences DataStore.

## Repository Layout

```text
git-good/
├── app/                 # Application entry, MainActivity, NavHost assembly, DI @Binds, permissions
├── build-logic/         # Gradle convention plugins & module-boundary verification task
├── core/
│   ├── model/           # Pure JVM: canonical domain types, enums, SI math, tunable config
│   ├── contracts/       # Pure JVM: Store ports, UseCase/Engine/Gateway interfaces, TransactionRunner, NavRoutes
│   ├── domain/          # Pure JVM: UseCase implementations, state machines, pure transforms
│   ├── testing/         # Pure JVM: in-memory fakes, fake clock/dispatchers, synthetic fixture builders
│   ├── ui-common/       # Shared Compose primitives & test helpers
│   ├── database/        # Room entities, DAOs, Store implementations, schema exports, catalog seed
│   └── prefs/           # Preferences DataStore + Keystore-backed Tink AEAD secret storage
├── engine/              # Pure JVM stateless math engines (capacity, prediction, calibration, xp)
├── infra/               # Android & external I/O adapters (timer, gemini, portability, fitnotes)
├── feature/             # Isolated vertical UI feature slices (Compose Screens + HiltViewModels)
├── tools/               # Developer tooling: `:tools:sim`, `design-reviewer/` (+ MCP), `skill-retro/` (+ MCP), & `scripts/`
├── docs/                # Living docs (CODEBASE_MAP, DECISIONS, UI_CONTRACTS, ITERATION_INFRA) + frozen archive/
└── training_data/       # Gitignored personal FitNotes backups (PII — never commit or ship)
```

- **Start Here:** Read [docs/CODEBASE_MAP.md](docs/CODEBASE_MAP.md) first (skip on Turn 1 as a `/swarm-harder` coordinator) to locate Views 1–30, `*UseCase`s, `:engine:*` entrypoints, Room/DataStore/Tink files, `XpEconomyConfig`, Obsidian Forge tokens, `:tools:sim`, and `app/src/debug/` hooks.
- **Specs, Archive & Infra:** Top-level `docs/` (`CODEBASE_MAP.md`, `DECISIONS.md`, `UI_CONTRACTS.md`, `ITERATION_INFRA.md`) are living docs — update them alongside code per `maintain-codebase-map`. Check [docs/DECISIONS.md](docs/DECISIONS.md) before structural/behavioral changes. Frozen historical v1 specs live in `docs/archive/` (do not use as current SSoT). Feedback-bundle, simulation, and Time-Machine integration contracts live in [docs/ITERATION_INFRA.md](docs/ITERATION_INFRA.md).
- **Workspace Skills (`.agents/skills/`):** `setup-env`, `project-docs`, `compose-mvvm-slice`, `verify-module`, `iterate-feedback`, `simulate-fitnotes`, `device-dogfood`, `maintain-codebase-map`, `restart-mcp`, and `swarm-harder` (plus plugin skills `gitgood-beta-loop` / `skill-retro` under `.agents/plugins/`).

## Toolchain & Platform Baseline

- **Android & Gradle:** `minSdk 28`, `compileSdk`/`targetSdk 36`, Gradle `9.4.1`, AGP `9.2.1`, **Java 11** target across ALL Android and pure-JVM modules (even when the Gradle daemon toolchain is JDK 21).
- **AGP 9 Built-In Kotlin:** Android modules MUST NOT apply `org.jetbrains.kotlin.android`. Pure-JVM modules apply `org.jetbrains.kotlin.jvm` aligned to AGP's bundled KGP version.
- **Cross-Platform Helper Scripts (`tools/scripts/`):** Prefer `node tools/scripts/gradle.mjs <tasks>` (lockfile-serialized, `--console=plain`, filtered `UP-TO-DATE` spam) over raw `gradlew`, `node tools/scripts/preview-snap.mjs` for Tier 1 headless `@Preview` renders (shares `.gradle.lock`), `node tools/scripts/annotate-snap.mjs` for PNG callout/side-by-side annotations, `node tools/scripts/sim.mjs` for `:tools:sim`, `node tools/scripts/audit-hygiene.mjs` for size/boundary/UI-lint/doc/skill checks, `node tools/scripts/adb-snap.mjs` for foldable-safe interactive ADB captures, `node tools/scripts/doctor.mjs` for workstation preflight, and `node tools/scripts/restart-mcp.mjs` (never raw `curl.exe` with `$env:`) to hot-restart workspace Antigravity MCP servers.
- **Debug Device Deployment (`:app:installDebug`):** Always install the **debug** variant via `node tools/scripts/gradle.mjs :app:installDebug` (never release, never raw `gradlew`) so `debugDesignReviewRoot` (`testTagsAsResourceId`, `gg_route:*`) and Time-Machine debug hooks stay active. After finishing any UI or `:app` change (`:feature:*`, `:core:ui-common`, `:app`), run `adb devices` — if an online `device` is connected, install via `:app:installDebug` and launch `me.fru1t.gitgood/.MainActivity` to keep the phone fresh for dogfooding (skip cleanly when no device is connected or on pure-JVM/docs-only edits). Do **not** run automated `adb-snap.mjs` on non-interaction UI changes — use Tier 1 `preview-snap.mjs` instead.
- **PowerShell 5.1 Traps:** Prefer `git grep -n <Symbol> -- <dirs>` (~100ms, respects `.gitignore`) over slow PowerShell `Get-ChildItem | Select-String` (~3.5s) for repo-wide code search. Never use `**` globs or `-Recurse` on `Select-String` (use `Get-ChildItem -Recurse -File` excluding `\build\` and `\.gradle\`); never pipe search hits to default `Select-Object Path,LineNumber,Line` tables (format with `Resolve-Path -Relative`); never redirect binary `adb exec-out screencap` with `>`; pass `-Encoding UTF8` to `Get-Content` for XML; avoid `python` inside the sandbox (use PowerShell or `node`); avoid inline `node -e` with nested quotes/regexes (pipe a multiline single-quoted here-string — `@'` + newline, body, then column-0 `'@ | node -` — or write a temporary script under `scratch/`); never pass comma-separated arrays to `Get-ChildItem -Filter` (`-Filter` takes one string; use `-Include` or `Where-Object`); avoid missing POSIX search binaries (`grep`, `rg`) — use `Get-ChildItem` + `Select-String`.
- **Sandbox & Local HTTP:** On Windows, `.\gradlew.bat` (`.lck`), `git add`/`commit` (`.git/index.lock`), `adb`, `android`, and `ConversationService` (`localhost:$ANTIGRAVITY_LS_ADDRESS`) require `BypassSandbox: true` after sandbox block; for local HTTP use `curl.exe --max-time 5` directly (never `Invoke-RestMethod` without timeout or unsandboxed `.ps1` wrapper scripts).
- **Swarm & Token Hygiene:**
  - **Never read all of `design-prototype/index.html`** — look up exact line ranges in [design-prototype/INDEX.md](design-prototype/INDEX.md).
  - **Thin Coordinator:** `/swarm` coordinators read only `docs/CODEBASE_MAP.md`, active specs, and public `:core:contracts` — never deep `*Impl.kt` or test files workers will read. When `/swarm-harder` is invoked, read **only** `.agents/skills/swarm-harder/SKILL.md` on Turn 1 (plus `swarm_pane` in Step 0) — let workers read `docs/CODEBASE_MAP.md` and domain skills. Start `/swarm` from a clean/committed tree so workers can use `workspace: "share"`; when using `workspace: "inherit"`, **never** let parallel workers run Gradle concurrently (use `gradle.mjs` or serialize through the coordinator).
  - **Tail Build Logs:** Never `read_file(StartLine=1)` on Gradle logs; grep `FAILED|e: file:|AssertionError` or read the tail of `build/logs/gradle-last.log`.
  - **Motion Fidelity Tiers:** In UI specs/briefs, explicitly separate *Tier-A Signature Animations* (must match mock choreography) from *Tier-B Deferrable* polish.
- **Dependency Catalog:** Centralize all library & plugin versions in `gradle/libs.versions.toml` and shared module config in `build-logic/`. During parallel multi-agent work, do NOT edit `settings.gradle.kts` or `gradle/libs.versions.toml` directly—stop and request catalog changes from the orchestrator.

## Architectural Ground Rules

1. **Google-Recommended MVVM (UDF):**
   - `Screen` (stateless Compose) → `@HiltViewModel` (`UiEvent` in, `StateFlow<UiState>` + `SharedFlow<UiEffect>` out).
   - ViewModels inject **only** `:core:contracts` interfaces (simple reads/CRUD may call Store ports directly; multi-repo or engine-backed flows call `*UseCase` interfaces).
   - Never put business math in Composables, ViewModels, `:core:database`, or `:infra:*`.
2. **Pure-JVM Core, Engines & Domain:**
   - `:core:model`, `:core:contracts`, `:engine:*`, `:core:domain`, and `:core:testing` MUST have **zero `android.*` imports** (`javax.inject` is allowed). This keeps unit tests fast and lets external JVM tools (e.g., offline engine tuning/simulation) consume them directly.
3. **Strict Module Boundaries:**
   - `:feature:*` modules NEVER import sibling `:feature:*` modules, `:core:database`, `:core:prefs`, `:core:domain`, `:engine:*`, or `:infra:*`.
   - Cross-feature navigation uses typed `@Serializable NavRoute`s and `SavedStateHandle` result keys defined in `:core:contracts` and wired in `:app`.
   - `:core:database`, `:core:prefs`, and `:infra:*` NEVER import `:engine:*` or `:core:domain`.
4. **Determinism, SI & Calendar Integrity:**
   - Always inject `ClockProvider` and `DispatcherProvider` from `:core:contracts`; never hardcode `System.currentTimeMillis()`, `LocalDate.now()`, or `Dispatchers.IO`.
   - Store and compare physical quantities in canonical SI (`kg`, `m`, `s`); localize only at the UI boundary.
   - Key gameplay, streaks, and calendar history off immutable `local_date` captured at creation time.
5. **Code Size & Hygiene:**
   - Keep Kotlin source files under a `~250–300` line soft cap; split proactively into focused files (`*Contract`, `*ViewModel`, `*Screen`, `*Components`, `*UiMapper`).
   - Leave no build errors and no new compiler warnings in touched files.

## Privacy, PII & Secrets (Non-Negotiable)

- **`training_data/` is PII:** Gitignored and never shipped in the APK. Agents may inspect files locally to understand formats/edge cases and write optional local-only tests guarded by `assumeTrue(file.exists())`, but **checked-in code and tests MUST use synthetic fixtures only**—never copy real rows, exercise logs, comments, names, or dates into git.
- **API Keys & Secrets:** Developer keys live in gitignored root `secrets.properties` (template in `secrets.properties.example`), never committed and never embedded in release builds. Runtime user secrets use Android Keystore-backed **Tink AEAD** (never deprecated `EncryptedSharedPreferences`) and are never written to Room, logs, or exported user data files.

## Verification Commands

```bash
node tools/scripts/gradle.mjs :checkModuleBoundaries :<jvm-module>:test
node tools/scripts/gradle.mjs :checkModuleBoundaries :<android-module>:testDebugUnitTest
node tools/scripts/gradle.mjs :app:assembleDebug
node tools/scripts/audit-hygiene.mjs
```
