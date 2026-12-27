# PHASE 01 — Repository Skeleton and Reproducible Build

**Objective:** สร้างโครง repository และคำสั่ง build/test ที่รันซ้ำได้  
**Dependencies:** Phase 00 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- จัด directory ตาม master structure เท่าที่จำเป็น
- pin toolchain versions และ document prerequisites
- เพิ่ม scripts สำหรับ format/lint/build/test ขั้นต่ำ
- สร้าง empty host/native build targets ที่ compile จริง ไม่มี fake success

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-01.1 — Repository Layout: สร้างโครงและ README/build instructions**
- **PR-01.2 — Toolchain & Build Targets: ตั้งค่า Gradle/Flutter/NDK/CMake ตาม ADR ที่อนุมัติ**
- **PR-01.3 — Local Quality Scripts: format/lint/build/unit-test scripts และ baseline test**

## 3. File Ownership / Allowed Paths
- `README.md`
- `apps/host/`
- `native/`
- `tools/build/`
- `tools/test/`
- `docs/build/`

## 4. Acceptance Criteria / Exit Gate
- [ ] clean checkout ทำตาม README แล้ว build ได้
- [ ] local quality script มี exit code ที่เชื่อถือได้
- [ ] ไม่มี dependency/version ที่ไม่ pin หรือไม่มีเหตุผล
- [ ] baseline test ผ่าน

## 5. Non-Goals / Guardrails
- ยังไม่ implement Engine lifecycle, VFS หรือ guest execution
- GitHub Actions เต็มรูปแบบยังไม่ใช่ gate บังคับหาก local scripts เพียงพอในช่วงเริ่มต้น

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---
