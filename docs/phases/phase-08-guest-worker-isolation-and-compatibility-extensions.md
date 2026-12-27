# PHASE 08 — Guest Worker Isolation and Compatibility Extensions

**Objective:** เพิ่มการแยก guest execution ตามความจำเป็นและกำหนด compatibility matrix  
**Dependencies:** Phase 07 PASS + ADR อนุมัติ  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- ทำ threat/performance review ว่า logical session isolation เพียงพอหรือไม่
- ถ้าต้องมี worker process ให้กำหนด Android component/process topology และ IPC contract
- กำหนด storage/capability boundary และ crash recovery
- สร้าง compatibility matrix เฉพาะ supported workload/API set

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-08.1 — Isolation Feasibility & ADR: compare in-process session vs worker process**
- **PR-08.2 — Worker IPC Contract: typed request/callback and identity model (only if approved)**
- **PR-08.3 — Worker Lifecycle: start/stop/death/restart/resource limits**
- **PR-08.4 — Compatibility Matrix & Tests: enumerate verified and unsupported cases**

## 3. File Ownership / Allowed Paths
- `guest/process/`
- `apps/host/android/.../services/`
- `apps/host/android/.../aidl/`
- `docs/compatibility/`
- `tests/process/`
- `tests/compatibility/`

## 4. Acceptance Criteria / Exit Gate
- [ ] ADR ระบุเหตุผลเลือก isolation model
- [ ] worker crash ไม่ทำ Engine/Host crash โดยไม่จำเป็น
- [ ] caller identity and permissions verified
- [ ] supported matrix มีผลทดสอบจริงในแต่ละ Android API/ABI ที่ระบุ

## 5. Non-Goals / Guardrails
- การแยก process ไม่เท่ากับ UID sandbox โดยอัตโนมัติ
- ห้ามประกาศ compatibility ที่ไม่มี test evidence
- หากไม่มีเหตุผลเชิง requirement ให้คง logical guest session ต่อไป

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---
