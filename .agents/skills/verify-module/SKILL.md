---
name: verify-module
description: >-
  Pre-completion verification checklist for any Android or pure-JVM module change
  in Git Good on Windows. Use before finishing any implementation task to verify
  module boundaries, unit/Robolectric tests, file sizes, compiler warnings, and
  PII/secrets/scope hygiene.
---

# Module Verification Runbook (Windows)

Run this checklist before reporting a task complete.

> **Windows Sandbox & Locking Note:** Always run Gradle through `tools/scripts/gradle-safe.ps1` (acquires `Global\GitGoodGradleLock` so concurrent sessions never collide on Kotlin/Gradle caches, enforces `--console=plain`, filters `UP-TO-DATE` spam, and writes the full log to `build/logs/gradle-last.log`). Avoid `--no-daemon` on consecutive runs. When inspecting failures in `build/logs/gradle-last.log`, grep `FAILED|e: file:|AssertionError` or tail the last 80 lines — never read the log from line 1.

## 1. Check Module Dependency Boundaries & Targeted Tests
Run boundaries and tests together in one serialized call:
- **Pure-JVM module** (`:core:model`, `:core:contracts`, `:core:domain`, `:core:testing`, `:engine:*`, `:tools:sim`):
  ```powershell
  powershell -NoProfile -File tools/scripts/gradle-safe.ps1 :checkModuleBoundaries :<module>:test
  ```
- **Android module** (`:core:ui-common`, `:core:database`, `:core:prefs`, `:infra:*`, `:feature:*`, `:app`):
  ```powershell
  powershell -NoProfile -File tools/scripts/gradle-safe.ps1 :checkModuleBoundaries :<module>:testDebugUnitTest
  ```
- **Fast red-green inner loop:** Filter to the single failing test class first (`--tests "me.fru1t.gitgood...MyTest"`) instead of mixing `:app:assembleDebug` into every retry.
- If you edited `:app` or shared contracts/core modules, verify the debug APK builds:
  ```powershell
  powershell -NoProfile -File tools/scripts/gradle-safe.ps1 :app:assembleDebug
  ```
- **Compiler warnings:** Confirm zero errors and zero new warnings in your touched files (remember `UP-TO-DATE` compile tasks do not reprint warnings — inspect warnings on the run that actually compiles your edited module).

## 2. Audit Diff Scope, File Sizes & Hygiene
Run the single repo hygiene audit script plus git diff checks:
```powershell
powershell -NoProfile -File tools/scripts/audit-hygiene.ps1 -Path <target-dir>
git status --short
git diff --stat
```
Verify every item below:
- [ ] **Scope lock:** Only files inside your assigned `Target Directory / Files` were created or modified. No unrequested edits to `settings.gradle.kts`, `gradle/libs.versions.toml`, `docs/`, or sibling packages.
- [ ] **File size cap:** Both `src/main` and `src/test` `.kt` files stay under the `~300`-line soft cap; split any file >350 lines proactively before finishing.
- [ ] **Pure-JVM & PII/Secrets hygiene:** `audit-hygiene.ps1` reports `0 android.* imports` in pure-JVM modules and `0` protected paths (`training_data/`, `secrets.properties`, `local.properties`, `.design-review/`, `build/sim-reports/`, `*.fitnotes`). Local-only tests reading `training_data/` or `secrets.properties` MUST guard with `assumeTrue`.
