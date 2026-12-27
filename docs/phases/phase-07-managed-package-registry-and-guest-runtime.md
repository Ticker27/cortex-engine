# PHASE 07 — Managed Package Registry and Guest Runtime

**Objective:** เพิ่ม workload descriptor, package registry และ managed guest lifecycle  
**Dependencies:** Phase 06 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- กำหนด descriptor schema และ validation
- implement register/update/remove/list package metadata
- map package/workload → session/runtime adapter
- enforce declared capabilities and storage namespace

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-07.1 — Guest Descriptor Contract: schema/version/capabilities/entrypoint**
- **PR-07.2 — Package Registry: validate, persist, duplicate/version policy**
- **PR-07.3 — Managed Runtime Adapter: guest load/start/stop through approved contract**
- **PR-07.4 — End-to-End Guest Flow: register → create session → run → stop → cleanup**

## 3. File Ownership / Allowed Paths
- `guest/api/`
- `guest/manifest/`
- `guest/registry/`
- `guest/runtime_adapter/`
- `native/src/package/`
- `tests/guest/`
- `tests/e2e/`

## 4. Acceptance Criteria / Exit Gate
- [ ] valid descriptor ถูก register และ invalid descriptor ถูก reject
- [ ] duplicate ID/version behavior ตรง spec
- [ ] capability ที่ไม่อนุญาตถูก deny
- [ ] end-to-end managed guest flow ผ่าน
- [ ] guest failure ถูก map เป็น structured error/event

## 5. Non-Goals / Guardrails
- ไม่ parse/launch arbitrary APK แล้วเรียกว่า Full Virtualization
- ไม่โหลด native plugin จาก untrusted remote source

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---
