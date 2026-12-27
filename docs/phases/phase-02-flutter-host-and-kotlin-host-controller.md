# PHASE 02 — Flutter Host and Kotlin Host Controller

**Objective:** ทำ Host Application ให้เปิดได้และแยก UI/control facade จาก Android lifecycle  
**Dependencies:** Phase 01 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- สร้าง Flutter AOT-capable Host build configuration ตาม Flutter version ที่ pin
- สร้าง typed Dart-to-Kotlin host API
- สร้าง Kotlin Host Controller/Service binding abstraction (ยังไม่ต้องมี Engine Service จริง)
- จัดการ Activity lifecycle, permission request และ event subscription lifecycle

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-02.1 — Flutter Host Shell: app entry, navigation shell, error/loading states**
- **PR-02.2 — Typed Platform API: platform channel/Pigeon contract, serialization tests**
- **PR-02.3 — Kotlin Host Controller: lifecycle facade, permission facade, mocked Engine client**

## 3. File Ownership / Allowed Paths
- `apps/host/flutter/lib/`
- `apps/host/android/app/src/main/kotlin/`
- `apps/host/android/app/src/main/AndroidManifest.xml`
- `tests/host/`

## 4. Acceptance Criteria / Exit Gate
- [ ] แอปเปิดและปิดได้โดยไม่มี crash
- [ ] Dart ↔ Kotlin typed request/response ผ่าน tests
- [ ] recreate Activity ไม่ทำให้ listener ซ้ำหรือ leak
- [ ] mock Engine แสดง READY/ERROR/UNAVAILABLE ได้ถูกต้อง

## 5. Non-Goals / Guardrails
- ไม่เรียก libvcore จาก Dart ใน isolated profile
- ไม่เพิ่ม Hidden API bypass หรือ reflection hacks

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---
