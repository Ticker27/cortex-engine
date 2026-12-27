# PHASE 05 — Engine Lifecycle, Session Manager and Event Bridge

**Objective:** ทำ runtime lifecycle และ session state machine ให้ทำงานครบ  
**Dependencies:** Phase 04 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- implement Engine state machine
- implement Session manager and transition validation
- define event envelope, ordering, request correlation and backpressure
- handle shutdown races, callback teardown, timeout and idempotency

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-05.1 — Engine State Machine: transitions, invalid state errors**
- **PR-05.2 — Session API: create/start/pause/resume/stop/destroy**
- **PR-05.3 — Event Queue & Callback: sequence IDs, bounded queue, callback lifecycle**
- **PR-05.4 — Lifecycle Integration: AIDL ↔ JNI ↔ Core end-to-end and race tests**

## 3. File Ownership / Allowed Paths
- `native/src/runtime/`
- `native/src/session/`
- `native/src/diagnostics/`
- `native/include/vortex/vortex_events.h`
- `apps/host/android/.../ipc/`
- `apps/host/flutter/lib/eventing/`
- `tests/runtime/`

## 4. Acceptance Criteria / Exit Gate
- [ ] ทุก valid transition ผ่าน
- [ ] ทุก invalid transition คืน error deterministically
- [ ] callback หลัง unregister/shutdown ไม่เกิด
- [ ] repeated start/stop และ Binder reconnect ผ่าน stress tests
- [ ] event ordering/correlation test ผ่าน

## 5. Non-Goals / Guardrails
- อย่าให้ callback เรียก Flutter/Dart โดยตรงจาก arbitrary native thread
- ห้ามมี unbounded event queue

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---
