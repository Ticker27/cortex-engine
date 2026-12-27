# PHASE 10 — Release Engineering, Migration and Operations

**Objective:** เตรียม release candidate, upgrade path, rollback และ operations runbook  
**Dependencies:** Phase 09 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- กำหนด versioning ของ app, protocol, C ABI, schema และ guest descriptor
- สร้าง release build/signing process ตาม secure handling
- สร้าง migration/rollback/recovery runbook
- จัดทำ support matrix, known limitations และ release checklist

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-10.1 — Version Policy: semantic/version compatibility rules**
- **PR-10.2 — Release Build & Artifact Checks: reproducible release build and symbol policy**
- **PR-10.3 — Migration/Rollback: schema compatibility and recovery validation**
- **PR-10.4 — Operations Docs & Release Candidate: runbook, known limitations, final gates**

## 3. File Ownership / Allowed Paths
- `docs/release/`
- `docs/operations/`
- `tools/build/`
- `tools/test/`
- `storage/migration/`

## 4. Acceptance Criteria / Exit Gate
- [ ] release build สำเร็จจาก clean checkout
- [ ] version compatibility checks ผ่าน
- [ ] migration/rollback ทดสอบได้
- [ ] crash/diagnostic collection ผ่าน privacy review
- [ ] support matrix และ limitations ตรงกับ evidence

## 5. Non-Goals / Guardrails
- binary updates ผ่าน Android package update
- ไม่มี hot-swap AOT/native library เป็น release assumption

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---
