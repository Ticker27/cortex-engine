# PHASE 1A TASK PACKET — REV2 (Expanded Scope, Draft)

**Status:** **REJECTED / SUPERSEDED** by Architect decision 2026-12-10; Phase 1A restored to Foundation Slice (`PHASE1A_FOUNDATION_TASK_PACKET.md`). Do not implement.  
**Task ID:** `CORTEX-P1-CONTROL-001` (Revision 2)  
**Base:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Architect directive (2026-12-10):** expand Phase 1A to include installation, slotting, migration, and lifecycle management of native and guest components.

## 1. Scope (expanded)

| Sub-gate | Scope | Related phase |
|---|---|---|
| 1A.1 | Control plane, HostFacade/EngineClient, status/list/logs, typed V2 | Phase 1 |
| 1A.2 | Package installation and package/storage lifecycle | Phase 3 |
| 1A.3 | Slot reservation/ownership/generation and guest lifecycle | Phase 2/5 |
| 1A.4 | Non-destructive storage migration (copy→verify→publish) | Phase 3 |
| 1A.5 | Native/guest lifecycle integration (readiness, attach, hooks, context) | Phase 4/5 |

**Still out of Phase 1A:** VPN/daemon behavior, Firebase/GMS SDK integration, full Android service-manager emulation, new MethodChannel contract without evidence. These remain later phases in `ARCHITECTURE_ROADMAP.md`.

## 2. Gates before branch creation

1. **ADR-006 formal approval** — currently PROPOSED (Official Review Package submitted).
2. **H-01** — **CLOSED 2026-12-10** (canonical `63abdb81…`, historical `69cd…`).
3. **Contract V2 static gate** — **APPROVED**; runtime tests are Phase 1A exit gate.

Branch `ai/control/phase-1` remains disabled until ADR-006 is formally approved.

## 3. Integration status (must be verified, not assumed)

The Architect note says integration was incorporated into the core without formal authorization. Current working tree verification:

- `git diff` shows only `tools/audit.py` modified.
- No runtime source integration exists in the working tree at this baseline.
- Do not claim installation/slot/migration/native/guest integration is present without source diff + tests.

**Action:** before Phase 1A implementation, produce an integration inventory against this packet; any existing code must be identified with commit/file/test evidence.

## 4. Deliverables

- Sub-gate implementations and tests for 1A.1–1A.5.
- Contract V2 runtime compatibility evidence.
- Install/slot/migration/lifecycle state machines + failure recovery tests.
- Parity mapping updates for every closed row; no UNKNOWN promoted without evidence.
- Device evidence tied to exact commit/APK hash.
- No merge to main without Architect approval.

## 5. Data risk

Installation/migration are destructive surfaces. Required constraints:

- copy→verify→publish; no legacy deletion without approved recovery plan.
- no migration execution without isolated fixture and rollback procedure.
- no package removal outside package-owned paths.
- stop if a test requires deleting user data.

## 6. Acceptance

- 1A.1: status from `:engine`; Host no direct Core imports for scoped ops.
- 1A.2: install/upgrade crash-safe; package-owned cleanup scope proven.
- 1A.3: four slots reserve/launch/stop/reuse with generation isolation.
- 1A.4: migration crash leaves legacy/active intact; no startup recursive delete.
- 1A.5: native/guest lifecycle parity tests for the verified call points.
- V2 runtime compatibility tests pass before Phase 1A close/merge.

## 7. Stop conditions

- ADR-006 not formally approved.
- Any runtime integration claimed without source/test evidence.
- A destructive test or migration without approved recovery.
- A call point removed or UNKNOWN upgraded without parity test.
- Any build/install without authorization.

## 8. Merge authority

Architect only. No merge to main.
