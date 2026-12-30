---
name: verify-module
description: >-
  Pre-completion verification checklist for any Android or pure-JVM module change
  in Git Good. Use before finishing any implementation task to verify
  module boundaries, unit/Robolectric tests, file sizes, compiler warnings, and
  PII/secrets/scope hygiene.
---

# Module Verification Runbook

Run this checklist before reporting a task complete.

> **Sandbox & Locking Note:** Always run Gradle through `node tools/scripts/gradle.mjs` (acquires `build/logs/.gradle.lock` so concurrent sessions never collide on Kotlin/Gradle caches, enforces `--console=plain`, filters `UP-TO-DATE` spam, and writes the full log to `build/logs/gradle-last.log`). Avoid `--no-daemon` on consecutive runs. When inspecting failures in `build/logs/gradle-last.log`, grep `FAILED|e: file:|AssertionError` or tail the last 80 lines — never read the log from line 1.

## 1. Check Module Dependency Boundaries & Targeted Tests
Run boundaries and tests together in one serialized call:
- **Pure-JVM module** (`:core:model`, `:core:contracts`, `:core:domain`, `:core:testing`, `:engine:*`, `:tools:sim`):
  ```bash
  node tools/scripts/gradle.mjs :checkModuleBoundaries :<module>:test
  ```
- **Android module** (`:core:ui-common`, `:core:database`, `:core:prefs`, `:infra:*`, `:feature:*`, `:app`):
  ```bash
  node tools/scripts/gradle.mjs :checkModuleBoundaries :<module>:testDebugUnitTest
  ```
- **Multi-module Gradle & batching hygiene:** Always pass `--continue` on multi-module runs so all compile/test errors surface in one pass (`node tools/scripts/gradle.mjs :checkModuleBoundaries :modA:testDebugUnitTest :modB:testDebugUnitTest --continue :app:assembleDebug`). Never invoke `gradle.mjs` in the same turn as `edit_file` (finish edits first, then run verification).
- **Fast red-green inner loop:** Filter to the single failing test class first (`--tests "me.fru1t.gitgood...MyTest"`) instead of mixing `:app:assembleDebug` into every retry.
- If you edited `:app` or shared contracts/core modules, verify the debug APK builds:
  ```bash
  node tools/scripts/gradle.mjs :app:assembleDebug
  ```
- **Compiler warnings:** Confirm zero errors and zero new warnings in your touched files (remember `UP-TO-DATE` compile tasks do not reprint warnings — inspect warnings on the run that actually compiles your edited module).

## 2. Audit Diff Scope, File Sizes & Hygiene
Run the single repo hygiene audit script plus git diff checks:
```bash
node tools/scripts/audit-hygiene.mjs --path <target-dir>
git status --short
git diff --stat
```
Verify every item below:
- [ ] **Scope lock:** Only files inside your assigned `Target Directory / Files` were created or modified. No unrequested edits to `settings.gradle.kts`, `gradle/libs.versions.toml`, `docs/`, or sibling packages.
- [ ] **File size cap:** `src/main` `.kt` files stay under the `~300`-line soft cap and `src/test` `.kt` files under `~350` lines; when test files exceed 350 lines, extract `*TestFixtures.kt` (like `DebriefTestFixtures.kt`) or split by concern rather than trimming real assertions.
- [ ] **Pure-JVM, UI lint & PII/Secrets hygiene:** `audit-hygiene.mjs` reports `0 android.* imports` in pure-JVM modules, `0` static UI lint violations (`#000000`/`0xFF000000`, raw `"✕"`, pictorial emojis), and `0` protected paths (`training_data/`, `secrets.properties`, `local.properties`, `.design-review/`, `build/sim-reports/`, `*.fitnotes`). Local-only tests reading `training_data/` or `secrets.properties` MUST guard with `assumeTrue`.

## 3. Live Verification Ladder (3-Tier Routing & Test-Pyramid ROI)

Choose the lightest tier covering what changed; place pure formatter/mapper/ViewModel checks in pure-JVM unit tests (never Robolectric static-presence smoke tests):

| Tier | Scope | Command / Mechanism |
| :--- | :--- | :--- |
| **Tier 1: Host Visual / Layout** | Static layout, typography, spacing, Obsidian Forge tokens, `344dp`/`390dp`/`674dp` breakpoints | `node tools/scripts/preview-snap.mjs --module <:feature:...> --fqn <pkg.FileKt.PreviewFn> --out-dir "<scratch>"` (emits exact full absolute PNG paths) → inspect PNG + `--component-tree` JSON via `read_file` |
| **Tier 2: State / VM / Bounds** | Real user interactions (`click`, focus, overflow parity), `UiEvent`/`UiEffect`, `344dp`/`320dp` tight bounds/IME insets, `NavResult` round-trips | `node tools/scripts/gradle.mjs :checkModuleBoundaries :<module>:testDebugUnitTest` (`createComposeRule()` Robolectric + Turbine) |
| **Tier 3: Live Device E2E** | Strictly interactive/device-only E2E: cross-screen nav, Room persistence, permissions, timer service, Day-T replays (never non-interaction layout renders) | `node tools/scripts/gradle.mjs :app:installDebug` + `node tools/scripts/adb-snap.mjs --disable-animations [--route <Route>] [--tap-tag <testTag>] [--dump-layout]` |

> **Preview Lock & Sandbox Note:** `tools/scripts/preview-snap.mjs` invokes `android preview render`, which shares `build/logs/.gradle.lock` with `tools/scripts/gradle.mjs` (never run concurrently with Gradle) and requires `BypassSandbox: true` on Windows.
