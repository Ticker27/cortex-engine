# PHASE 04 — Native C ABI, JNI Bridge and libvcore

**Objective:** เชื่อม Kotlin Engine Service กับ Native Core ภายใน process เดียวกัน  
**Dependencies:** Phase 03 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- กำหนด public C ABI version 1 ตาม ADR
- สร้าง C++ shared library libvcore.so
- สร้าง JNI adapter ที่ register native methods และ convert types
- กำหนด ownership, error mapping, thread rules และ explicit initialize/shutdown

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-04.1 — C ABI Contract: headers, opaque handles, enums, errors, ownership**
- **PR-04.2 — Native Core Skeleton: CMake target, core context, deterministic error returns**
- **PR-04.3 — JNI Registration: RegisterNatives, reference/error handling, native thread rules**
- **PR-04.4 — Engine Service Integration: load/init/status/shutdown libvcore in :engine**

## 3. File Ownership / Allowed Paths
- `native/include/vortex/`
- `native/src/core/`
- `native/jni/`
- `apps/host/android/.../jni/`
- `tests/native/`
- `tests/jni/`

## 4. Acceptance Criteria / Exit Gate
- [ ] libvcore โหลดใน Engine PID เท่านั้นตาม isolated profile
- [ ] JNI smoke test เรียก C ABI ได้
- [ ] C ABI version mismatch/invalid args คืน error ที่กำหนด
- [ ] handle lifetime/double release ถูกตรวจสอบ
- [ ] JNI_OnLoad ไม่ทำ engine initialization หนัก

## 5. Non-Goals / Guardrails
- ห้าม expose C++ types/STL across ABI
- ห้ามเก็บ JNIEnv* ข้าม thread
- ห้ามอ้างว่า Dart FFI เรียก Engine process ได้

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---
