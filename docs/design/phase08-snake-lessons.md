# Phase 08 Design Notes — บทเรียนจาก Snake (design-only, ยังไม่ implement)

> ที่มา: `snake/reference/reports/SNAKE_COMPLETE_ANALYSIS.md` (read-only evidence,
> ห้าม copy/link/load/package ไบนารีของ Snake — ดู `snake/reference/README.md`)
> การตัดสินใจ: ผู้ใช้เลือก keep Managed Runtime เป็นสายหลัก (2026-12-28) —
> เอกสารนี้บันทึกการออกแบบเชิงสำรวจคู่กันเท่านั้น **ไม่มีโค้ด Phase 08 ในรอบนี้**
> ตาม sequential phase policy (Master §19–20) การ implement รอ Phase 05–07 gate

## สิ่งที่ Snake พิสูจน์แล้ว (evidence ในเอกสารอ้างอิง)

- โครงสร้าง 4 process slots `:p0`…`:p3` แต่ละ slot มี ProxyActivity (รวม `_L`
  variant), ProxyService, ProxyJobService, ProxyContentProvider อย่างละชุด
  (28 proxy components) — manifest พิสูจน์ได้แค่นี้ runtime semantics ไม่ทราบ
- DaemonService + DaemonInnerService เป็น subsystem แยกสำหรับ background execution
- SystemCallProvider (ContentProvider) เป็น protocol surface ภายในแอป
- `libengine.so` (JNI_OnLoad เท่านั้นที่ export) + Java native bridge 13+2 methods
  ที่ชื่อ obfuscate — mapping ไม่พิสูจน์ ห้ามเดา

## Adopt — นำมาใช้ในการออกแบบ Phase 08 ของ Cortex Engine

| บทเรียน | การนำไปใช้ (เชิงออกแบบ) |
|---|---|
| Slot model เป็น registry ชัดเจน | ออกแบบ `SlotRegistry` เป็น contract: slot id, process name, component adapters, state, quota — ไม่ใช่การ hardcode process ไว้ใน UI/business logic |
| แยก adapter ต่อ component type | Proxy-style adapter ขนาดเล็กที่ delegate ไป managed runtime กลางตัวเดียว; ห้าม logic กระจายตาม slot |
| Daemon เป็น subsystem แยก | ออกแบบ background execution lifecycle แยกจาก session lifecycle (Phase 05) พร้อม crash recovery ของตัวเอง |
| Application/Activity แยกหน้าที่ชัดเจน | คงเดิม: `MainActivity` เป็น Android adapter, business logic อยู่หลัง typed contracts |

## Defer — รอ gate/ADR ก่อน (ห้าม implement ใน Phase 05–07)

- การสร้าง guest worker processes จริง (`:p0`… แบบ multi-slot) — ต้องมี ADR
  เรื่อง isolation model + threat review (Phase 08 PR-08.1) และพิสูจน์ว่า
  logical session อย่างเดียวไม่พอ
- เครือข่าย/VPN interception — subsystem ของ Phase 09 เท่านั้น
- การรัน guest workload นอก managed contract (Full APK Virtualization) —
  feasibility track แยกตาม ADR-007 ต้องมี capability matrix + spike ที่นิยามแคบ

## Reject — ไม่นำมาใช้

- การก๊อปปี้/โหลด/แพ็กเกจไฟล์ `.so`/DEX ของ Snake ในทุกกรณี
- Reflection/hidden-API เป็นแกนของ bridge (ใช้ typed AIDL/JNI contracts แทน)
- การอ้างว่า 4 slots = รองรับ guest 4 ตัว หรือ arbitrary APK จากหลักฐาน manifest
- VPN/permission/business logic เฉพาะแอปของ Snake

## คำถามเปิด (แมปจาก Snake §10 → งานของเรา)

| คำถามจากเอกสาร Snake | งานที่ต้องทำก่อน implement Phase 08 |
|---|---|
| Slot scheduling/allocation semantics คืออะไร | PR-08.1: เขียน slot lifecycle state machine + allocation policy เอง แล้วทดสอบกับ managed workload |
| Protocol ผ่าน ContentProvider/Service คืออะไร | ไม่ใช้ ContentProvider เป็น IPC หลัก — คง AIDL; ถ้าต้องการ provider adapter ให้ทำ ADR แยก |
| JNI registration ของ Snake เป็นอย่างไร | ไม่เกี่ยวข้อง — Cortex ใช้ `RegisterNatives` ของตัวเองที่ contract ระบุชัดแล้ว |
| `@0x7f100041` process attribute คืออะไร | ไม่มีผลกับเรา — process ของ Cortex ประกาศใน manifest เอง (`:engine` ปัจจุบัน, slots ในอนาคต) |

## Exit criteria ก่อนเริ่มโค้ด Phase 08

1. ADR อนุมัติ isolation model (in-process session vs worker process) พร้อมเหตุผล
2. Capability matrix ที่อ้างได้เฉพาะส่วนที่ผ่านการทดสอบจริง
3. Threat model (Phase 09 input) และ resource quota ต่อ slot
4. Phase 05–07 exit gates ผ่านก่อน (sequential policy)
