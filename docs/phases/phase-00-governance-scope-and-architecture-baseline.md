# PHASE 00 — Governance, Scope and Architecture Baseline

**Objective:** กำหนดขอบเขตและล็อก contract/decision ก่อนเขียน runtime code  
**Dependencies:** ไม่มี  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- อนุมัติ ADR-001 ถึง ADR-007 หรือแก้ไขให้ตรง product goal
- แยก MVP Managed Runtime ออกจาก Full APK Virtualization
- ระบุ Android/Flutter/NDK toolchain targets และ ABI targets เป็น decision record
- กำหนด ownership, PR rules, test strategy และ requirement IDs

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-00.1 — Product Scope & Requirements: สร้าง requirement catalogue, MVP/non-goals, terminology**
- **PR-00.2 — Architecture & ADR Baseline: ยืนยัน process model, bridge model, security boundaries**
- **PR-00.3 — Contracts Index & Governance: กำหนดตำแหน่ง contract, versioning, ownership, templates**

## 3. File Ownership / Allowed Paths
- `docs/00_MASTER_ARCHITECTURE.md`
- `docs/DECISIONS.md`
- `docs/PR_WORKFLOW.md`
- `docs/TEST_STRATEGY.md`
- `docs/AGENT_HANDOFF.md`
- `docs/contracts/ (index only)`

## 4. Acceptance Criteria / Exit Gate
- [ ] Architecture review ผ่านทุก layer
- [ ] ไม่มีความขัดแย้งระหว่าง FFI/JNI/AIDL/process model
- [ ] MVP scope และ non-goals ถูกเขียนชัด
- [ ] ทุก requirement มี ID และ owner

## 5. Non-Goals / Guardrails
- ยังไม่สร้าง Native Core หรือ virtualization mechanism
- ห้ามเริ่ม implementation ที่ต้องใช้ contract ซึ่งยังไม่อนุมัติ

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---
