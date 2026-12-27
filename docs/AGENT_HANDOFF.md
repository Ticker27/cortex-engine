# VORTEXION — AI Agent Handoff and Work Rules

## 1. Source of Truth Order
1. Approved ADRs
2. Approved public contracts (`docs/contracts`, C headers, AIDL schema)
3. Master Architecture
4. Phase specification and PR acceptance criteria
5. Existing implementation and tests

ถ้าเอกสารขัดแย้งกัน Agent ต้องหยุดจุดที่ขัดแย้งและรายงาน ห้ามเลือกตีความเองหรือเปลี่ยน source of truth โดยพลการ

## 2. Mandatory Task Packet
ก่อนเริ่มงาน Agent ต้องได้รับ:
- Phase ID และ PR ID
- objective / in-scope / out-of-scope
- allowed files และ file owner
- dependency PRs/contract versions
- exact acceptance criteria
- test commands and required environment
- interfaces ที่ต้องใช้ (อ้างอิงไฟล์/เวอร์ชัน)

## 3. Prohibited Behaviors
- ห้ามสร้างชื่อ API, class, field, enum หรือ error code ที่ไม่มีใน contract โดยไม่เสนอ contract PR
- ห้ามเปลี่ยน public API หรือ schema แบบ backward-incompatible ใน implementation PR
- ห้ามเพิ่ม Hidden API bypass, Binder interception, system-wide hooks, stealth behavior หรือ self-modifying code เป็นวิธีแก้ปัญหาโดยไม่ผ่าน security/architecture review
- ห้ามอ้างว่า arbitrary APK support ทำงานแล้วจากการเปิด Activity/โหลด APK ได้เพียงบางส่วน
- ห้ามนำ dependency ใหม่เข้ามาโดยไม่ระบุ license, version, purpose และ maintenance risk
- ห้ามแก้ test ให้ผ่านด้วยการลบ assertion หรือเปลี่ยน expected behavior โดยไม่มี requirement change
- ห้ามสร้าง placeholder implementation ที่ตอบ success ทั้งที่ยังไม่ทำงาน

## 4. Required Agent Output
เมื่อจบงานต้องส่ง:
1. summary ของสิ่งที่สร้าง/แก้
2. รายการไฟล์ที่เปลี่ยน
3. API/contract ที่แตะ
4. test commands และผลที่รันจริง
5. known limitations / skipped tests
6. risks และ follow-up PR
7. PR description พร้อม acceptance checklist

## 5. Cross-Agent Coordination
- Contract Owner เป็นผู้อนุมัติ public API
- Architecture Owner เป็นผู้อนุมัติ boundary/ADR
- Native, Android, Flutter และ QA Agents ห้ามแก้ shared contract ซ้อนกัน
- ถ้าต้องแก้ไฟล์ shared ให้สร้าง Contract Change PR ก่อน แล้วจึงแตก implementation PR ตาม layer

## 6. Definition of Agent Completion
งานยังไม่ถือว่าเสร็จเพียงเพราะไฟล์ compile ได้ ต้องผ่าน behavior tests และ acceptance criteria ที่ระบุใน Phase spec ด้วย


---
