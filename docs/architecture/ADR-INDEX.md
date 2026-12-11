# ADR Index — Proposed Decisions

**Status:** all ADRs below are **Proposed**. None is approved; no implementation may treat one as settled.  
**Owner:** Architect.  
**Rule:** each ADR needs context, options, decision, consequences, tests, and a version/contract impact note before implementation.

| ADR | Topic | Current problem (baseline `ea41dc3`) | Options (not a decision) | Phase | Status |
|---|---|---|---|---|---|
| ADR-001 | Control-plane state ownership | `Engine` is process-local; `MainActivity` reads local objects (`CP-HOST-003`) | A) `:engine` authoritative + typed IPC; B) local state with explicit staleness (rejected direction per roadmap) | 1 | **Accepted 2026-12-10** — `ADR-001-control-plane-ownership.md` |
| ADR-002 | Slot identity and generation | `SlotAllocator` exists but launch takes caller slot; identity has no generation (`CP-SLOT-001`) | A) `GuestIdentity(package,user,slot,generation)` server-owned; B) process-local reservation | 2 | Proposed |
| ADR-003 | Package/storage lifecycle and removal scope | install/remove partially rollback; DE/external cleanup absent; JVM locks only | A) transactional install + full package-owned cleanup; B) keep current and document gaps (not acceptable for Phase 3) | 3 | Proposed |
| ADR-004 | Native IO semantics and readiness | `faccessat` flags → ENOSYS; `statx` unverified; per-hook proof absent; readiness collapsed into one boolean | A) separate NativeLoaded/RulesRegistered/HooksInstalled/PolicyVerified/RuntimeReady + explicit unsupported flags; B) keep boolean with documented limits | 4 | Proposed |
| ADR-005 | Migration protocol and retention | destructive migration removed; no migration implemented | A) copy→verify→publish with retention; B) no migration (fresh installs only) with explicit product decision | 3 | Proposed (prior D1–D12 not approved; `phase.1.1new.md` unavailable) |
| ADR-006 | Host Facade and contract versioning | UI imports Core; untyped maps; no request IDs/timeouts | A) typed request/result DTOs + additive method constants + Host Facade; B) keep MethodChannel maps and wrap minimally | 1 | **Proposed — awaiting approval** — `ADR-006-host-facade-contract.md` |
| ADR-007 | Component virtualization coverage | 51 components declared; PingBinder placeholders; no shared dispatcher | A) shared adapter contract, incremental managers; B) per-component implementations (rejected as duplication) | 6 | Proposed |

## ADR dependency order

```text
ADR-001 (control ownership)
  ├─ ADR-006 (Host Facade / contract)
  ├─ ADR-002 (slot identity)
  │    └─ ADR-007 (component coverage)
  └─ ADR-003 (package/storage)
       └─ ADR-005 (migration)

ADR-004 (native IO) is parallel but must not claim RuntimeReady before ADR-001 status contract exists.
```

## Required before Phase 1 code

- ADR-001 approved (2026-12-10); ADR-006 still under review.
- Contract policy fixed: KEEP V2, additive changes only.
- A Phase 1 task packet (see `PHASE1_TASK_PACKET.md`) accepted.
- No edits to `EngineContract.kt` / `MainActivity.kt` before ADR-006 approval.

## Supporting parity registers

- `PARITY_REQUIREMENT.md` — binding full-parity rule
- `PROTOTYPE_SOURCE_INVENTORY.md` — source counts and coverage gaps
- `PROTOTYPE_TO_CORTEX_CALL_MAPPING.md` — prototype → Cortex mapping
- `FIREBASE_GMS_CLASSIFICATION.md` — Required/Optional/Unverified
- `PERMISSION_MATRIX.md` — manifest/request/check/API usage
- `NATIVE_PARITY_INVESTIGATION.md` — 13 JNI methods and dynamic mechanisms
- `PARITY_TEST_REGISTER.md` — PT-01…PT-18 test linkage
- `ADR-006-FORMAL-REVIEW.md` — formal review package
- `ADR-006-OFFICIAL-REVIEW-PACKAGE.md` — full ADR + official checklist
- `PHASE1A_FOUNDATION_TASK_PACKET.md` — approved-scope draft (Foundation Slice)
- `PHASE1A_DEPENDENCY_TEST_GATES.md` — dependencies and exit gates
- `PHASE1A_OPEN_QUESTIONS.md` — Phase 1A unknowns
- `INTEGRATION_INVENTORY.md` — source/call-point/process inventory
- `BRANCH_READINESS_REPORT.md` — branch gate status
- `PHASE1_TASK_PACKET_REV2.md` — rejected expanded scope (historical)
- `../verification/AUDIT_ALLOWLIST_REVIEW.md` — scoped audit allowlist + negative test
- `../verification/audit-negative-test.txt` — negative test output
- `../verification/audit-allowlist.diff` — exact audit diff
- `CONTRACT_V2_TEST_EVIDENCE.md` — static 22/22 evidence (runtime not run)
- `H01_ARTIFACT_LINEAGE.md` — received-artifact lineage; canonical open

## Current gate status (2026-12-10)

- ADR-001: accepted.
- ADR-006: formal review submitted; not approved.
- Contract V2: static gate approved; runtime gate not verified.
- H-01: open; lineage correction proposed.
- Branch: not created.
