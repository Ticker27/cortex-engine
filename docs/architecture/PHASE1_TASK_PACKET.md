# PHASE 1 TASK PACKET — Control/API + Host Facade (Phase 1A)

**Status:** REV1 — superseded by `PHASE1A_FOUNDATION_TASK_PACKET.md` (Foundation Slice, Architect-fixed).  
**Parity context:** Phase 1A is a foundation slice, not full prototype parity. It is governed by `PARITY_REQUIREMENT.md`; the full prototype system is covered by `ARCHITECTURE_ROADMAP.md` phases 1B–10. Phase 1A must not claim parity for any prototype call point not in its scope.

```text
TASK ID: CORTEX-P1-CONTROL-001
PHASE: 1 (Phase 1A: read-only status/list/logs/service resolution)
TEAM / OWNER: Control/API Agent + Host/Dart Agent (one integrator)
BASE REPOSITORY + SHA: Ticker27/cortex-engine @ ea41dc37d64b184d546a6f7c268e5b27dbc1e697
TARGET BRANCH: ai/control/phase-1 (to be created by Integrator)
```

## OBJECTIVE

ทำให้ `:engine` เป็นเจ้าของ authoritative runtime status และให้ Host/Dart อ่านสถานะผ่าน Host Facade + typed IPC แทนการ import Core objects โดยตรง — **Phase 1A เท่านั้น** (status, list packages, logs, service resolution) ยังไม่แตะ slot lifecycle หรือ install/launch orchestration

## IN SCOPE

1. **Contract (additive):**
   - `EngineContract`: เพิ่ม method constants `METHOD_STATUS`, `METHOD_LIST_PACKAGES`, `METHOD_LOGS`, `METHOD_RESOLVE` (มีอยู่แล้ว) และ key/result constants ที่จำเป็น
   - New typed DTOs ใน `engine:api` (ไม่ parcel ซ้ำกับ `ClientConfig`): `EngineStatus`, `PackageSummary`, `LogPage`, `EngineResult`/`EngineError`
   - Contract policy: **KEEP V2** — additive methods/keys only; no existing semantics change; V3 requires a separate ADR.
2. **Server:**
   - `SystemCallProvider` รองรับ method ใหม่; ตอบจาก state ของ `:engine` (`Engine.role`, `processName`, packages, slot allocator state, native/hook readiness, migration state ถ้ามี)
   - คำตอบต้องมี `RESULT_*` code + typed payload; unknown method → `RESULT_BAD_REQUEST`
3. **Client/Facade:**
   - `HostFacade` (host/android) รับ MethodChannel call, validate args, เรียก `EngineClient`
   - `EngineClient` ใช้ `ContentResolver.call` ไป `com.cortex.engine.systemcall`; timeout, request ID, error normalization
   - `MainActivity` เปลี่ยน status/logs/apps ไปใช้ Facade; ลบ direct imports ของ `Engine`, `PackageRepository`, `EngineLog` สำหรับ read-only operations
4. **Tests:**
   - JVM/contract: Bundle round-trip, unknown method, version mismatch, typed error mapping
   - Device: status ต้องรายงาน `process=com.cortex:engine` (ไม่ใช่ main) + package count + slot state; logs ต้องเป็นของ `:engine`
5. **Docs:**
   - `HOST_API.md` รายชื่อ method, args, results, errors, version
   - อัปเดต `CALL_POINT_REGISTER.md` + ADR-001/ADR-006 เป็น Accepted **หลัง** Architect อนุมัติ

## OUT OF SCOPE

- Slot reservation/lifecycle (Phase 2)
- Package install/remove/migration (Phase 3)
- Native hook changes (Phase 4)
- Guest Activity/Context lifecycle changes (Phase 5)
- Real service managers (Phase 6); `PingBinder` remains for names outside the status/list/logs surface
- Dart UI redesign (Phase 7)
- VPN/daemon behavior (Phase 8)

## INPUT EVIDENCE

- `docs/reference/snake/EVIDENCE_REGISTER.md` E-01..E-08 (เฉพาะ E-02/E-04 ที่เกี่ยวกับ bootstrap/host; ห้ามตีความ MethodChannel ของ prototype)
- `docs/reference/snake/EVIDENCE_VERIFICATION.md` (H-01 blocker: ยังไม่ปิด)
- `docs/architecture/CALL_POINT_REGISTER.md` CP-HOST-001, CP-HOST-003, CP-CTRL-001, CP-SERVICE-001, CP-STORAGE-001
- R1 device report `phase-1.1-R1-native-syscall-safety.md` (baseline behavior)

## CURRENT SOURCE PATHS

| Path | Current role |
|---|---|
| `engine/api/src/main/kotlin/com/cortex/engine/api/EngineContract.kt` | wire method/key/result constants (VERSION=2) |
| `engine/api/src/main/kotlin/com/cortex/engine/api/IClientConfig.kt` | client config contract |
| `engine/stub/src/main/kotlin/com/cortex/engine/stub/SystemCallProvider.kt` | `:engine` provider; only resolve |
| `engine/core/src/main/kotlin/com/cortex/engine/core/EngineServer.kt` | PingBinder registration |
| `engine/core/src/main/kotlin/com/cortex/engine/core/Engine.kt` | process-local state |
| `host/android/app/src/main/kotlin/com/cortex/MainActivity.kt` | direct Core calls + MethodChannel |
| `host/lib/main.dart` | untyped MethodChannel client |
| `engine/core/src/main/kotlin/com/cortex/engine/core/apps/PackageRepository.kt` | package index (server-owned) |
| `engine/core/src/main/kotlin/com/cortex/engine/core/SlotAllocatorImpl.kt` | slot state (not wired) |

## EXPECTED CALL FLOW (new)

```text
Flutter UI
  → MethodChannel "cortex/engine"
  → HostFacade (validate args, requestId)
  → EngineClient (ContentResolver.call → content://com.cortex.engine.systemcall)
  → SystemCallProvider.call(METHOD_STATUS/LIST_PACKAGES/LOGS)
  → EngineServer/Engine (:engine process state)
  → typed EngineResult (code + payload)
  → HostFacade maps to MethodChannel result
```

**Forbidden:** `MainActivity` → `PackageRepository` / `GuestLauncher` / `Engine` / `Native` for these read-only operations.

## CONTRACT / STATE CHANGES

- **KEEP V2 (approved):** new method constants and new keys are additive; no parcel field reorder; no existing result-code change. V3 is required for any breaking change and needs a separate ADR.
- Status payload must explicitly state `processName` and whether it came from `:engine`.
- No new authoritative state in the main process.

## ACCEPTANCE CRITERIA

1. Host status response reports `process=com.cortex:engine` on device.
2. `MainActivity` no longer imports `Engine`, `PackageRepository`, `EngineLog`, `GuestLauncher`, `AppInstaller`, `Native` for status/logs/apps.
3. Unknown method, version mismatch, and provider-unavailable return typed errors (no silent empty maps).
4. Request timeout is bounded; no unbounded Binder wait in UI.
5. `packages.json` count shown in UI equals server `PackageRepository.all().size`.
6. `PingBinder` services are not reported as real managers; status lists them explicitly as `stub`.
7. Contract tests pass in CI; device evidence ties to exact commit + APK SHA.

## TESTS REQUIRED

- **Unit/contract:** `EngineResult` mapping, Bundle round-trip, unknown method, version mismatch, timeout mapping.
- **Integration:** `SystemCallProvider` status/list/logs response shape from `:engine` (Robolectric/instrumentation or device).
- **Device:** install exact APK; call status via UI and via `content call`; confirm process field, package count, slot count, native/hook readiness; logs from server.
- **Static:** `rg` assertion that MainActivity has no forbidden imports.

## DEVICE TEST REQUIRED?

YES — **read-only** status/list/logs/service-resolution calls only. No install/uninstall of guest apps, no data writes, no process kills. Exact APK SHA-256 required in report.

## DATA RISK / PERMISSION

None expected: read-only IPC. Binder call requires no new Android permission (same app). If any write is needed, stop and re-scope.

## DELIVERABLES

- Phase 1A code on `ai/control/phase-1`
- `HOST_API.md`
- Updated `CALL_POINT_REGISTER.md` (CP-HOST-003 → Implemented via Facade; CP-CTRL-001 extended)
- Contract tests + CI log
- Device evidence report (exact APK hash, commands, exit codes)
- ADR-001/ADR-006 decision record (Proposed → Accepted only after Architect)

## STOP CONDITIONS

- ADR-006 not approved (ADR-001 approved 2026-12-10; V2 additive policy fixed).
- Status cannot be obtained from `:engine` without inventing new cross-process state.
- Any change would require altering slot/install/native behavior.
- Any test would mutate user data or require installing a guest APK.
- Received evidence conflict (H-01) is treated as blocking for citing bundle identity in the report.

## MERGE AUTHORITY

Architect only. No merge to `main`; PR #1 remains untouched.

## BRANCH / START GATE (Architect decision F)

Branch `ai/control/phase-1` is authorized **only after all three**:

1. ADR-006 formally approved (currently **PROPOSED — FORMAL REVIEW SUBMITTED**)
2. H-01 checked and closed (currently **OPEN — closure proposed**)
3. Contract V2 compatibility: static gate **APPROVED** (2026-12-10); runtime tests after branch, before Phase 1A close/merge

Until then: no branch, no implementation, no source changes.
