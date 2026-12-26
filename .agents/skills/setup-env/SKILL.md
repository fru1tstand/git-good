---
name: setup-env
description: >-
  Verifies and bootstraps a Git Good workstation from fresh clone to ready-to-build
  using `node tools/scripts/doctor.mjs`, configuring Android SDK (`local.properties`),
  Android CLI (`android`) for Git Good Lab, Git Good Lab dependencies/plugin link,
  optional `secrets.properties`, and smoke tests.
---

# Workstation Setup & Onboarding (`setup-env`)

Use this skill when onboarding onto a new machine, switching Antigravity / Jetski workstations, or diagnosing broken Gradle/ADB/MCP tooling.

## 1. Run Preflight Doctor
Run the cross-platform diagnostic script first:
```bash
node tools/scripts/doctor.mjs
```
It checks:
- **Node.js ≥ 22.5** with built-in `node:sqlite`
- **JDK 21** (`JAVA_HOME` / `java -version`)
- **Android SDK** (`compileSdk 36` + `platform-tools/adb`) and `local.properties`
- **Android CLI (`android`)** (`android --version` + `android sidecar --help` — required for Git Good Lab 60fps live mirroring & Compose `testTag` inspection)
- **`tools/design-reviewer/` & `tools/skill-retro/`** dependencies and bundled `dist/app.html`
- **Antigravity plugin links** (`~/.gemini/config/plugins/gitgood-lab` → `.agents/plugins/gitgood-lab`, `~/.gemini/config/plugins/skill-retro` → `.agents/plugins/skill-retro`)
- **Optional** `secrets.properties` and connected ADB devices

## 2. Apply Safe Auto-Fixes
If `local.properties`, `tools/design-reviewer` or `tools/skill-retro` deps/UI bundles, or the `~/.gemini/config/plugins/{gitgood-lab,skill-retro}` symlinks/junctions are missing, run:
```bash
node tools/scripts/doctor.mjs --fix
```
> Note: Creating the `~/.gemini/config/plugins/gitgood-lab` link writes outside the workspace; retry outside the terminal sandbox if prompted.

## 3. Manual Steps (Only If Flagged by Doctor)
- **JDK 21 / Android SDK Platform 36:** Install via Android Studio SDK Manager (or `sdkmanager "platforms;android-36" "platform-tools"`) and set `JAVA_HOME` / `ANDROID_HOME`.
- **Android CLI (`android`) — Required for Git Good Lab:** Powers 60fps live mirroring (`device-hub` sidecar) and Compose `testTag` layout inspection (`android layout`). Visit `https://goo.gle/android-cli` or run the OS installer, then initialize/update:
  - **Windows (Command Prompt / PowerShell):**
    `curl -sL https://goo.gle/android-cli -o install.cmd && install.cmd && del install.cmd` then `android init`
  - **macOS (Apple Silicon & Intel) / Linux:**
    `curl -fsSL https://goo.gle/android-cli | bash` (downloads and executes `install.sh` for your architecture), then `android init`
  - To upgrade an older install lacking `sidecar`: run `android update`.
- **Optional Gemini API Key:** Copy `secrets.properties.example` → `secrets.properties` (gitignored) if working on Gemini AI Coach features.
- **Physical Device / Emulator:** Enable USB Debugging on your Android device (or launch an AVD) and confirm `adb devices` shows `device`.

## 4. Smoke-Test the Workspace
Verify the build, hygiene checks, and Git Good Lab tests all pass:
```bash
node tools/scripts/audit-hygiene.mjs
node tools/scripts/gradle.mjs :checkModuleBoundaries
npm --prefix tools/design-reviewer test
```
If a device is attached, build and install the debug APK:
```bash
node tools/scripts/gradle.mjs :app:installDebug
```
Then open **Git Good Lab** from the Antigravity sidebar or call `open_beta_lab` to confirm the live device cockpit connects.
