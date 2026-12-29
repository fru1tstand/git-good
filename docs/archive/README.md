# Archived v1 Specifications (`docs/archive/`)

> **Status:** Historical reference only — **do not use these files as the current source of truth.** Many contracts, schemas, and UI specs here were superseded during v1 implementation and post-MVP iteration.

## Replacement Map (Archived Doc → Living Source of Truth)

| Archived `v1` Document | Living Replacement / SSoT |
| :--- | :--- |
| `v1 PRD.md` | Live code + [`../DECISIONS.md`](../DECISIONS.md) + [`../v1.1 PRD.md`](../v1.1%20PRD.md) |
| `v1 impl ARCHITECTURE.md` | [`../../AGENTS.md`](../../AGENTS.md) + [`../CODEBASE_MAP.md`](../CODEBASE_MAP.md) |
| `v1 impl API_CONTRACTS.md` | `core/contracts/src/main/**` + [`../CODEBASE_MAP.md`](../CODEBASE_MAP.md) §3–4 + [`../DECISIONS.md`](../DECISIONS.md) |
| `v1 impl DATA_MODEL.md` | `core/database/src/main/**` + `core/database/schemas/` + [`../CODEBASE_MAP.md`](../CODEBASE_MAP.md) §5 |
| `v1 XP_ECONOMY.md` | `core/model/src/main/kotlin/me/fru1t/gitgood/core/model/XpEconomyConfig.kt` + [`../DECISIONS.md`](../DECISIONS.md) (ADR-007/017/018) |
| `v1 STRUCTURAL_UI_SPEC.md` | [`../UI_CONTRACTS.md`](../UI_CONTRACTS.md) + `feature/*/src/main/**` |
| `v1 VISUAL_DESIGN.md` | [`../../design-prototype/DESIGN_TOKENS.md`](../../design-prototype/DESIGN_TOKENS.md) + `core/ui-common/.../theme/` + [`../UI_CONTRACTS.md`](../UI_CONTRACTS.md) |
| `v1 INTERACTION_SPEC.md` | [`../UI_CONTRACTS.md`](../UI_CONTRACTS.md) + [`../DECISIONS.md`](../DECISIONS.md) (ADR-014/016/017) |
| `v1 UI_DESIGN_HANDOFF.md` | [`../UI_CONTRACTS.md`](../UI_CONTRACTS.md) + [`../../design-prototype/INDEX.md`](../../design-prototype/INDEX.md) |
| `v1 impl IMPLEMENTATION_PLAN.md` | Completed historical greenfield build-out plan (`docs/CODEBASE_MAP.md` for live layout) |

Use `node tools/scripts/docs-index.mjs query "<terms>" --include-archive` only when researching historical rationale.
