# Phase 1A — Dependency & Test Gates

**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Scope:** Foundation Slice only (`CORTEX-P1A-FOUNDATION-001`)

## 1. Dependency graph

```text
ADR-006 formal approval
    └─ branch authorization
         ├─ V2 contract implementation
         │    └─ runtime compatibility tests
         ├─ SystemCallProvider status/list/logs
         │    └─ process-boundary evidence
         └─ HostFacade/EngineClient
              └─ MainActivity rewiring
                   └─ no-direct-Core static check

Integration inventory accepted ──┐
H-01 closed (satisfied) ─────────┤
V2 static gate (satisfied) ──────┘
```

## 2. Gates

| Gate ID | Gate | Evidence | Status | Blocks |
|---|---|---|---|---|
| G-0 | ADR-006 formal approval | signed official package | PENDING | branch |
| G-1 | H-01 closed | H-01 docs | PASS | — |
| G-2 | V2 static compatibility | 22/22 static | PASS | — |
| G-3 | Integration inventory review | `INTEGRATION_INVENTORY.md` | SUBMITTED | branch |
| G-4 | Foundation scope approval | this packet | PENDING | branch |
| G-5 | Audit negative test | `audit-negative-test.txt` | PASS | audit closure |
| G-6 | Branch creation | Architect approval | NOT AUTHORIZED | implementation |
| G-7 | V2 runtime compatibility | device/Bundle tests | NOT VERIFIED | phase close |
| G-8 | Process-boundary proof | `process=:engine` evidence | NOT VERIFIED | phase close |
| G-9 | No Core imports in MainActivity | static scan | NOT VERIFIED | phase close |
| G-10 | PingBinder labeled stub | status payload | NOT VERIFIED | phase close |
| G-11 | Server-unavailable error path | negative test | NOT VERIFIED | phase close |

## 3. Required runtime tests (Phase 1A exit)

1. **Bundle round-trip** — status/list/logs payloads survive provider call.
2. **Unknown method** — typed `RESULT_BAD_REQUEST`, no crash.
3. **Provider unavailable** — typed `PROVIDER_UNAVAILABLE`, no local fallback.
4. **Malformed JSON** — typed `INTERNAL`, no partial success.
5. **Deadline/timeout** — UI remains responsive; `DEADLINE_EXCEEDED` documented.
6. **Process proof** — status reports `com.cortex:engine`, not `com.cortex`.
7. **PingBinder honesty** — service state is `stub`.
8. **No-direct-Core** — static import scan passes after rewiring.

## 4. Exit criteria

Phase 1A closes only when G-7…G-11 pass with device evidence, and no out-of-scope file is changed. Merge requires Architect approval.

## 5. Evidence rules

- Exact commit and APK SHA-256 per run.
- Raw command, exit code, timestamp.
- `NOT VERIFIED` is not PASS.
- Static PASS is not runtime PASS.
