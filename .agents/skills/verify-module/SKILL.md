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

## 1. Check Module Dependency Boundaries
```powershell
.\gradlew.bat :checkModuleBoundaries
```
- Confirm zero forbidden `project()` dependencies (no feature→feature, no data/infra→engine/domain, no `android.*` in pure-JVM modules).

## 2. Run Targeted Tests
- **Pure-JVM module** (`:core:model`, `:core:contracts`, `:core:domain`, `:core:testing`, `:engine:*`):
  ```powershell
  .\gradlew.bat :<module>:test
  ```
- **Android module** (`:core:ui-common`, `:core:database`, `:core:prefs`, `:infra:*`, `:feature:*`, `:app`):
  ```powershell
  .\gradlew.bat :<module>:testDebugUnitTest
  ```
- If you edited `:app` or shared contracts/core modules, also verify the debug APK builds:
  ```powershell
  .\gradlew.bat :app:assembleDebug
  ```
- Check compiler output for **zero errors and zero new warnings in your touched files**.

## 3. Audit Diff Scope, File Sizes & Hygiene
Run:
```powershell
git status --short
git diff --stat
```
Verify every item below:
- [ ] **Scope lock:** Only files inside your assigned `Target Directory / Files` were created or modified. No unrequested edits to `settings.gradle.kts`, `gradle/libs.versions.toml`, `docs/`, or sibling packages.
- [ ] **File size cap:** Check line counts on new/edited `.kt` files; proactively split any file exceeding `~300` lines:
  ```powershell
  Get-ChildItem -Path <target-dir> -Recurse -Filter *.kt | ForEach-Object { "{0,4}  {1}" -f (Get-Content $_.FullName).Count, $_.FullName }
  ```
- [ ] **Pure-JVM check (if editing `:core:model`, `:core:contracts`, `:core:domain`, `:core:testing`, or `:engine:*`):** Confirm zero `import android.` statements anywhere in the module.
- [ ] **PII & Secrets check:** Confirm zero references to personal data from `training_data/` in checked-in code/tests (local-only tests reading `training_data/` or `secrets.properties` MUST guard with `assumeTrue`), and confirm `secrets.properties` and `local.properties` are not staged or modified.
