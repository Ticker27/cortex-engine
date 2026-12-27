# Cortex Engine Contracts Index (Phase 00.3 / PR-00.3)

ที่ตั้งของสัญญาที่ห้ามเปลี่ยนโดยไม่ผ่าน Contract Owner review
เอกสารแม่บท: `docs/00_MASTER_ARCHITECTURE.md` §9–§12

| Contract | Location | Version | Status |
|---|---|---|---|
| C ABI v1 (types, handles, errors) | `native/include/vortex/vortex_types.h`, `vortex_api.h`, `vortex_events.h` | API 1 / Protocol 1 | Implemented (core + JNI, Phase 04 skeleton) |
| AIDL IPC | `apps/host/android/app/src/main/aidl/com/cortex/engine/` | Protocol 1 | Implemented (Phase 03 skeleton) |
| Dart ↔ Kotlin host channel | `apps/host/lib/features/engine/engine_client.dart`, `MainActivity.kt` | Channel contract v1 | Implemented (Phase 02 skeleton) |
| Guest workload descriptor | `guest/manifest/vortex-workload.schema.json` | Schema 1 | Schema + validator only; runtime is Phase 07 |
| VFS metadata index | `storage/schema/vfs-metadata.schema.json` | Schema 1 | Design baseline; implementation is Phase 06 |

## C ABI v1 functions

```text
vortex_api_version() / vortex_protocol_version() / vortex_capabilities()
vortex_engine_create / vortex_engine_destroy
vortex_engine_initialize / vortex_engine_shutdown / vortex_engine_get_state
vortex_engine_set_event_callback          (native event envelope, §10)
vortex_session_create / vortex_session_destroy / vortex_session_lookup
vortex_session_start / pause / resume / stop
vortex_session_get_state / vortex_session_get_id
```

Ownership: `vortex_engine_create` ให้ handle ที่ caller เป็นเจ้าของจน destroy;
session handle เป็นของ engine registry — `vortex_session_destroy` ถอดออกจาก
registry และ free, ห้ามใช้ต่อหรือ destroy ซ้ำ. Struct ทุกตัวที่ขยายได้ต้องตั้ง
`struct_size` และตรวจ `api_version` ก่อนใช้ (ดู header comment).

## Error codes (`vortex_status_t`)

| Code | Name | Meaning |
|---|---|---|
| 0 | `OK` | สำเร็จ |
| 1 | `INVALID_ARGUMENT` | null/buffer/ค่าว่าง/ขนาด struct ไม่พอ |
| 2 | `INVALID_STATE` | transition ไม่ถูกต้องสำหรับ state ปัจจุบัน |
| 3 | `NOT_FOUND` | ไม่พบ session id |
| 4 | `ALREADY_EXISTS` | session id ซ้ำ |
| 5 | `CAPACITY_EXCEEDED` | เกิน `max_sessions` |
| 6 | `VERSION_MISMATCH` | `api_version` ไม่ตรง |
| 7 | `INTERNAL` | native library โหลดไม่ได้หรือ internal error |
| 8 | `NOT_INITIALIZED` | engine ยังไม่ initialize หรือ shutdown แล้ว |

ชื่อเดียวกันนี้ใช้ข้าม AIDL และ Dart channel; `tools/audit.py` ตรวจว่า
header / Kotlin (`VortexErrorCodes`) / Dart (`kVortexErrorNames`) ตรงกันเสมอ

## AIDL (Protocol 1)

`IVortexEngineService`: `getProtocolVersion`, `getCapabilities`,
`getEngineStatus`, `initialize(VortexEngineConfig)`, `shutdown`,
`createSession`, `startSession`, `pauseSession`, `resumeSession`,
`stopSession`, `destroySession`, `getSessionState`,
`registerCallback` / `unregisterCallback` (ด้วย `IVortexEventCallback`)

ทุก method ที่เปลี่ยน state คืน error code ตามตารางข้างบน
ห้ามส่ง native handle หรือ `Bundle` เป็น data model หลัก (Master §9.1)

## Dart ↔ Kotlin channels

| Channel | Direction | Methods |
|---|---|---|
| `com.cortex/engine` | Dart → Kotlin (MethodChannel) | `getStatus`, `initialize`, `shutdown`, `createSession`, `startSession`, `pauseSession`, `resumeSession`, `stopSession`, `destroySession`, `getSessionState` |
| `com.cortex/events` | Kotlin → Dart (EventChannel) | `{type, detail, sequence}` |

## Event envelope

Native (`vortex_events.h`): `struct_size`, `protocol_version`, monotonic
`sequence`, `request_id`, `event_type`, engine/session state, `session_id[64]`
IPC (`IVortexEventCallback.onEvent`): `eventType`, `detail`, `sequence`,
`timestampMonotonicNanos` — ปัจจุบัน Engine Service เป็นผู้ส่ง IPC events
หลังทุก operation ผ่าน **bounded queue ขนาด 256** (`BoundedEventQueue`):
Binder thread enqueue แบบ non-blocking, dispatcher thread เดียวส่งตามลำดับ
FIFO; overflow ใช้ drop-oldest และนับใน `droppedCount` (Master §10) —
การผูก native callback (`vortex_engine_set_event_callback`) เข้ากับ queue
นี้คือ Phase 05 follow-up (PR-05.3b) โดย contract ของ native event
ไม่เปลี่ยนแปลง

## Versioning rules

- เปลี่ยน field/order ของ `VortexEngineConfig` parcelable = wire-format change
  ต้อง bump protocol และบันทึก migration note (Master §15, PR Workflow §10)
- เพิ่ม error code ได้โดยไม่ bump version; เปลี่ยนความหมายของ code เดิมไม่ได้
- เพิ่ม capability bit ใน `vortex_capabilities()` ได้; ห้าม reuse bit ที่เลิกใช้
