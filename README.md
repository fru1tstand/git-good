# Git Good

Single-user, offline-first Android fitness tracker (`me.fru1t.gitgood`) built with Kotlin, Jetpack Compose, Dagger/Hilt, MVVM (`UI → Domain → Data`), Room SQLite, and Preferences DataStore.

## Quickstart

1. **Clone the repository** and open it in **Antigravity** (or your agentic IDE of choice).
2. **Bootstrap & verify your workstation** by invoking the **`setup-env`** skill (`.agents/skills/setup-env/SKILL.md`), or run the preflight script directly:
   ```bash
   node tools/scripts/doctor.mjs
   node tools/scripts/doctor.mjs --fix
   ```
3. **Run a quick smoke check:**
   ```bash
   node tools/scripts/audit-hygiene.mjs
   node tools/scripts/gradle.mjs :checkModuleBoundaries
   ```

## Common Developer Commands

All helper scripts under `tools/scripts/` are cross-platform zero-dependency Node `.mjs` (Windows, macOS, Linux):

```bash
# Serialized Gradle runner (enforces --console=plain, filters UP-TO-DATE spam, logs to build/logs/gradle-last.log)
node tools/scripts/gradle.mjs :checkModuleBoundaries :feature:today:testDebugUnitTest
node tools/scripts/gradle.mjs :app:installDebug

# Repo hygiene, pure-JVM boundaries, PII guard, and doc/index freshness
node tools/scripts/audit-hygiene.mjs

# Pure-JVM FitNotes simulation CLI (:tools:sim)
node tools/scripts/sim.mjs replay --db training_data/<backup>.fitnotes --out build/sim-reports/replay

# Foldable-aware ADB launch + screenshot capture
node tools/scripts/adb-snap.mjs --route TodayHub --name today_hub
```

## Key Docs & Tooling

- [AGENTS.md](AGENTS.md) — Project ground rules, architecture invariants, and PII/secrets policy
- [docs/CODEBASE_MAP.md](docs/CODEBASE_MAP.md) — Fast index of Views 1–30, modules, UseCases, engines, and tokens
- [tools/design-reviewer/README.md](tools/design-reviewer/README.md) — **Git Good Lab** MCP App (live device mirror, FitNotes Time-Machine, and `swarm-harder` feedback dispatch; plugin bundled in `.agents/plugins/gitgood-lab/`)
