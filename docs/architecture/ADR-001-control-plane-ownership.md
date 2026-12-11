# ADR-001 — Engine Control-Plane Ownership

**Status:** ACCEPTED (Architect decision, 2026-12-10)  
**Phase:** 1  
**Related:** `PHASE1_TASK_PACKET.md` (CORTEX-P1-CONTROL-001), `CALL_POINT_REGISTER.md` CP-HOST-003, CP-CTRL-001

## Context

At baseline `ea41dc3`, `Engine` is a process-local singleton. `MainActivity` reads its own `Engine` instance and directly calls `PackageRepository`, `GuestLauncher`, `EngineLog`, and `Native`. The `:engine` process has its own `Engine` instance and currently registers placeholder `PingBinder`s. Nothing makes the `:engine` instance authoritative, and UI status can describe the wrong process.

## Decision

1. The `:engine` process is the **single authoritative control plane** for Engine runtime state.
2. Host/UI must read runtime state through a typed Engine API/IPC surface, not through process-local Core objects.
3. Main-process `Engine` remains a process bootstrap/locator only; it is not a source of truth for packages, slots, native readiness, or service registration.
4. `PingBinder` registrations are **stubs**, must be reported as `stub`, and must not be described as working managers.
5. No cross-process shared mutable state without an explicit contract and version.

## Consequences

- Phase 1A must add a server-side `status`/`list`/`logs` response source.
- `MainActivity` must lose direct Core imports for these read-only operations.
- Phase 2 will extend the same authority with slot lifecycle.
- Phase 6 will replace `PingBinder` stubs with real managers only when implemented.
- Contract additions must remain backward-compatible under V2 (see ADR-006).

## Rejected alternative

Process-local status with best-effort refresh — rejected because it cannot distinguish main-process state from `:engine` state and violates the handoff's one-owner rule.
