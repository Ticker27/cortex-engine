# PHASE 1A — Foundation Slice Task Packet (Updated)

**Status:** DRAFT — **NOT AUTHORIZED** (branch gate open)  
**Task ID:** `CORTEX-P1A-FOUNDATION-001`  
**Version:** 2 (updated per Architect directive 2026-12-10 21:46)  
**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`

## 1. Authorized preparation scope (8 items only)

| # | Item | Owner | Call point |
|---|---|---|---|
| 1 | Engine Control Plane owned by `:engine` | Control/API | CP-CTRL-001 |
| 2 | HostFacade | Host/API | new CP-HOST-010 |
| 3 | EngineClient | Host/API | new CP-HOST-011 |
| 4 | Typed Contract V2 (additive) | Control/API | CP-API-001 |
| 5 | Status / List / Logs server-side | Control/API | CP-CTRL-002…004 |
| 6 | MainActivity via Facade only | Host | CP-HOST-003 (fix) |
| 7 | Process boundary verification | QA | G-8 |
| 8 | Typed error handling | Control/API | CP-CTRL-005 |

## 2. Explicitly deferred (separate phases, not removed)

Installation · Package & storage lifecycle · Slot allocation/ownership · Guest lifecycle & launch orchestration · Non-destructive migration · Native/JNI integration · VPN/Network · Manager service implementation.

Each deferred item keeps its mapping row and Evidence reference. Deferral is complexity control, never scope reduction.

## 3. Contract additions (V2 additive only)

| Name | Value | Constraint |
|---|---|---|
| `METHOD_STATUS` | `engine.v1.status` | new |
| `METHOD_LIST_PACKAGES` | `engine.v1.list_packages` | new |
| `METHOD_LOGS` | `engine.v1.logs` | new |
| `KEY_REQUEST_ID` | `engine.v1.request_id` | new |
| `KEY_STATUS_JSON` | `engine.v1.status_json` | new |
| `KEY_PACKAGES_JSON` | `engine.v1.packages_json` | new |
| `KEY_LOGS_JSON` | `engine.v1.logs_json` | new |

`VERSION` stays 2. No existing key/method/result code/semantics change. No `ClientConfig` parcel change.

## 4. Error semantics (must be explicit)

| Condition | Result |
|---|---|
| Unknown method | `RESULT_BAD_REQUEST` |
| Version mismatch | `RESULT_VERSION_MISMATCH` |
| Provider unavailable | typed `PROVIDER_UNAVAILABLE` (host-level) |
| Malformed JSON | typed `INTERNAL` |
| Deadline exceeded | typed `DEADLINE_EXCEEDED` |
| Server down | typed error; **never** local-state fallback presented as server state |

## 5. Acceptance criteria

1. Status reports `process=com.cortex:engine`.
2. `MainActivity` imports no Core runtime objects for these operations.
3. `PingBinder` shown as `stub`.
4. Package count equals server index size.
5. Logs originate from `:engine`.
6. All error paths typed; no silent empty success.
7. Static import scan passes.
8. Runtime V2 tests pass (exit gate).

## 6. Stop conditions

ADR-006 not formally approved · integration inventory not reviewed · any out-of-scope source change · destructive operation proposed · STUB reported as implemented · static reported as runtime PASS.

## 7. Merge authority

Architect only. No merge to `main`. No branch until gates pass.
