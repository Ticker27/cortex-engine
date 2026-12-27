# PHASE 09 — Security, Reliability, Performance and Observability

**Objective:** ทำ hardening และพิสูจน์ behavior ภายใต้ failure/stress  
**Dependencies:** Phase 08 PASS หรือ ADR กำหนด target  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- complete threat model and attack surface review
- validate all IPC/native inputs and capability enforcement
- add structured diagnostics/redaction
- test service death, storage corruption, overload, concurrency and resource ceilings
- measure baseline and approve performance targets

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-09.1 — Threat Model & Input Hardening: trust boundaries, validation, abuse limits**
- **PR-09.2 — Reliability & Recovery: process death, retry/idempotency, storage recovery**
- **PR-09.3 — Diagnostics: structured logs, metrics, redaction, export policy**
- **PR-09.4 — Performance & Stress: benchmark suite, p50/p95, memory, backlog limits**

## 3. File Ownership / Allowed Paths
- `docs/security/`
- `native/src/diagnostics/`
- `apps/host/android/`
- `tests/security/`
- `tests/reliability/`
- `tests/performance/`

## 4. Acceptance Criteria / Exit Gate
- [ ] ทุก public boundary มี negative tests
- [ ] no secret leakage in logs
- [ ] stress/recovery suite ผ่าน
- [ ] performance report ใช้ target device/sample size ที่ระบุ
- [ ] thresholds ได้รับอนุมัติและบังคับใช้ใน test

## 5. Non-Goals / Guardrails
- ไม่เพิ่ม stealth/anti-inspection behavior
- ไม่ใช้ obfuscation เป็น security boundary

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---
