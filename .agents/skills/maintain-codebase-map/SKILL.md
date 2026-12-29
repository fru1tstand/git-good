---
name: maintain-codebase-map
description: >-
  Keeps `docs/CODEBASE_MAP.md`, `docs/ITERATION_INFRA.md`, and `docs/v1 impl
  DECISIONS.md` synchronized after route, module, UseCase, engine, token, or
  architectural invariant changes.
---

# Maintain Codebase Map & ADR Log Runbook

Run this checklist whenever a change adds, removes, moves, or renames routes, `:feature:*` slices, `*UseCase`s, `:engine:*` entrypoints, Room/DataStore/Tink files, design tokens, debug launch extras, or structural invariants.

## 1. Verify Against Live Source Files
Never update docs from memory — verify every path and symbol against the repository:
```powershell
Get-ChildItem -Path feature -Recurse -Filter *Screen.kt | Select-Object -ExpandProperty FullName
Get-ChildItem -Path core/domain/src/main -Recurse -Filter *UseCaseImpl.kt | Select-Object -ExpandProperty FullName
Select-String -Path core/contracts/src/main/kotlin/me/fru1t/gitgood/core/contracts/nav/NavRoute.kt -Pattern 'data (object|class) '
```

## 2. Synchronize `docs/CODEBASE_MAP.md`
- **Views 1–30 table:** Keep every `NavRoute`, owning `:feature:*` module, `*Screen.kt`, `*ViewModel.kt`, and in-screen overlay path accurate.
- **UseCases & Engines:** Update interface → implementation rows if any `*UseCase` or `:engine:*` entrypoint changed.
- **Persistence / Tokens / Tooling:** Refresh Room DB version/DAOs, DataStore/Tink qualifiers, `core/ui-common` theme files, `:tools:sim` modes, and `app/src/debug/` extras if touched.
- **Stay lean:** Target `~120–160` lines total — link out to full specs in `docs/` rather than duplicating prose.

## 3. Update `docs/ITERATION_INFRA.md` (Only When Contracts Change)
If `gitgood-feedback/v1` fields, `gg_route:<Route>` emission, `day_workout.json` schema, `:tools:sim` CLI flags, or `app/src/debug/` launch extras changed, update `docs/ITERATION_INFRA.md` and the corresponding skill (`iterate-feedback`, `simulate-fitnotes`, or `device-dogfood`).

## 4. Record Architectural Decisions in `docs/v1 impl DECISIONS.md`
Append a concise new `### ADR-0XX: <Title>` entry (with **Decision** and **Why**) when changing:
- Module dependency rules or Gradle convention plugins.
- Persistence schema strategy, secret storage, or backup/portability format.
- Determinism, SI, `local_date`, XP economy, or calibration invariants.
- Cross-feature navigation, testing stack, or UI accessibility contracts.

Do **not** rewrite superseded ADRs silently; mark the old entry `*(Superseded by ADR-0XX)*` and add the new one.

## 5. Final Checks
- Confirm every relative link and file path in `docs/CODEBASE_MAP.md` exists on disk.
- Run `node tools/scripts/audit-hygiene.mjs --strict-docs` to verify `CODEBASE_MAP.md` routes, screens, ViewModels, UseCases, links, and index freshness.
- `docs/INDEX.md` and `design-prototype/INDEX.md` auto-refresh via `.agents/hooks.json` (`PreToolUse` on `git add`/`git commit`); `git commit` also runs `CODEBASE_MAP.md` drift detection (`force_ask` if drift > 0). Manual refresh: `node tools/scripts/docs-index.mjs`.
- Confirm zero PII from `training_data/` appears in any doc or example.
- Leave completed historical specs inside `docs/archive/` untouched.
