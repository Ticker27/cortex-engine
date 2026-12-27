# PHASE 06 — Virtual File System and Storage Namespace

**Objective:** สร้าง VFS สำหรับข้อมูลที่ VORTEXION เป็นเจ้าของพร้อม durability  
**Dependencies:** Phase 05 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- define virtual root per workload/session
- implement path normalization and traversal protection
- implement app-private storage backend and metadata schema
- support quota, atomic writes, recovery/reconciliation and migrations

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-06.1 — VFS Contract & Schema: operations, namespace, metadata version**
- **PR-06.2 — Path Layer: normalize, resolve, prevent traversal/symlink escape**
- **PR-06.3 — Storage Backend: read/write/list/delete, atomic commit, quota**
- **PR-06.4 — Recovery & Migration: interrupted write, metadata mismatch, migration tests**

## 3. File Ownership / Allowed Paths
- `native/src/storage/`
- `native/src/vfs/`
- `storage/schema/`
- `storage/migration/`
- `tests/vfs/`
- `tests/storage/`

## 4. Acceptance Criteria / Exit Gate
- [ ] path traversal tests ผ่าน
- [ ] quota/no-space/permission errors ตรง contract
- [ ] interrupted write recovery ไม่ทำ metadata เสียหาย
- [ ] concurrent operations ผ่านตาม defined locking policy
- [ ] migration test จาก schema ก่อนหน้าไป schema ใหม่ผ่าน

## 5. Non-Goals / Guardrails
- VFS ใช้เฉพาะ virtual namespace ของ VORTEXION
- ไม่ใช้ PLT/GOT hooks หรือ Seccomp เป็น path mapper

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---
