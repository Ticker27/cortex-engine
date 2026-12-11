# Evidence → Requirement → Module → Test Traceability

**Status:** Phase 0 draft — requirements are design implications, not approved product requirements  
**Source:** `docs/reference/snake/EVIDENCE_REGISTER.md` §8 (E-01…E-08)  
**Rule:** PROBABLE/CANDIDATE evidence is not promoted here; UNKNOWN stays UNKNOWN.

| EvID | Evidence (confidence) | Design implication (proposed) | Target module | Candidate test | Status |
|---|---|---|---|---|---|
| E-01 | Slot-indexed proxy families P0–P3 for Activity/Service/Provider/Job (FACT) | One managed runtime boundary per slot; one lifecycle contract for all component adapters | `engine:stub`, `engine/core` lifecycle | multi-slot reservation/launch/release; component dispatch per slot | Proposed |
| E-02 | `SystemCallProvider` + per-slot `ProxyContentProvider` (FACT) | Bootstrap and service-resolution endpoints are explicit, versioned, tested before Guest Activity | `engine/stub`, `engine/api`, `engine/core` | provider attach positive/negative; resolve method; version mismatch | Proposed |
| E-03 | 13 custom JNI declarations dynamically registered (FACT) | Small typed JNI surface; version native surface; test registration independently of guest launch | `engine:native`, `engine/core` | RegisterNatives count; JNI round-trip; ABI/API matrix | Proposed |
| E-04 | Flutter host + 3 MethodCall closures; channel name UNKNOWN (FACT + UNKNOWN) | Host/Dart is presentation/command adapter only; runtime authority behind API/IPC | `host/lib`, `host/android`, `engine:api` | Host Facade contract tests; channel schema tests | Proposed |
| E-05 | Native library has process/memory/ELF inspection imports (FACT); use per path UNKNOWN | Native runtime is a separate subsystem with security review; do not clone anti-tamper behavior | `engine:native` | import/capability inventory; no-clone review checklist | Proposed |
| E-06 | Snapshot version pairing libapp/libflutter/log (FACT) | Pin/verify native/runtime build compatibility in CI | `tools/`, CI | snapshot hash equality gate | Proposed |
| E-07 | 51 declared components incl. large proxy surface (FACT) | Implement components incrementally; never claim compatibility from declaration alone | `engine:stub` | per-component implementation matrix | Proposed |
| E-08 | Unknown semantics: channel names, Native methods, constructors, slot logic, paths, VPN/daemon (UNKNOWN) | Uncertain features behind explicit interfaces; defer until evidence or product decision | all | open-question closure tests | Proposed |

## Open questions carried forward

See `docs/reference/snake/OPEN_QUESTIONS.md`. No open question may be converted into a requirement without an Architect decision.

## Traceability rules

1. Every approved requirement must cite an EvID and a test ID.
2. Every implemented call point must appear in `docs/architecture/CALL_POINT_REGISTER.md`.
3. A phase is not PASS if a release-critical requirement has no test evidence.
4. Reference facts are not runtime specifications unless the call path is proven.
