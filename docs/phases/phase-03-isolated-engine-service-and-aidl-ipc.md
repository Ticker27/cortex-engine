# PHASE 03 — Isolated Engine Service and AIDL IPC

**Objective:** สร้าง Engine Service แยก process และสัญญา IPC ที่ Host เรียกได้  
**Dependencies:** Phase 02 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- ประกาศ Engine Service ใน process :engine ตาม Android policy
- กำหนด AIDL request/response/callback แบบ typed และ versioned
- ทำ protocol negotiation/capability query
- ทำ bind/unbind, timeout, Binder death และ reconnect state

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-03.1 — IPC Contract: AIDL interfaces/parcelables, protocol version, error semantics**
- **PR-03.2 — Engine Service Skeleton: service process, health/status endpoint, lifecycle**
- **PR-03.3 — Host Binder Client: connection state, callback registration, binder-death handling**

## 3. File Ownership / Allowed Paths
- `apps/host/android/.../aidl/`
- `apps/host/android/.../ipc/`
- `apps/host/android/.../services/`
- `tests/ipc/`

## 4. Acceptance Criteria / Exit Gate
- [ ] ยืนยัน PID ของ Host และ Engine ต่างกัน
- [ ] Host bind แล้วอ่าน protocol/status ได้
- [ ] service restart/Binder death แจ้ง Host อย่างถูกต้อง
- [ ] callback unregister และ reconnect ไม่เกิด duplicate delivery
- [ ] invalid protocol/request ถูกปฏิเสธชัดเจน

## 5. Non-Goals / Guardrails
- ห้ามส่ง native pointers/handles ผ่าน Binder
- ห้ามใช้ Bundle เป็น contract หลัก
- ยังไม่มี guest process หรือ arbitrary APK execution

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---
