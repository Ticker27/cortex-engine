# VORTEXION — Architecture Decision Records

สถานะทุกข้อเป็น **PROPOSED** จนกว่าเจ้าของโครงการ/Architecture Owner จะอนุมัติ

## ADR-001: MVP Scope — Managed Runtime
- **ข้อเสนอ:** เริ่มด้วย Managed Runtime ที่รับ workload ซึ่งออกแบบตาม VORTEXION contract
- **เหตุผล:** ลดจำนวน Android framework semantics ที่ต้องจำลอง และทำให้ส่งมอบ/ทดสอบเป็น Phase ได้
- **ผลกระทบ:** ห้ามโฆษณาว่ารองรับ arbitrary APK; Full APK Virtualization เป็น feasibility track แยก
- **ทางเลือก:** Full APK Virtualization ตั้งแต่ต้น ซึ่งมีความเสี่ยงด้าน compatibility และ scope สูง

## ADR-002: Production Process Profile — Isolated Engine
- **ข้อเสนอ:** Host Flutter อยู่ main process; Engine Service และ Native Core อยู่ `:engine`
- **เหตุผล:** แยก lifecycle/address space ของ Native Engine ออกจาก UI และสร้าง IPC boundary ที่ตรวจสอบได้
- **ผลกระทบ:** Host ควบคุม Engine ผ่าน AIDL; Dart FFI ไม่เรียก Native Core ในอีก process
- **ข้อควรทราบ:** `:engine` ไม่ได้ให้ UID sandbox แยกจาก Host โดยอัตโนมัติ

## ADR-003: Bridge Ownership
- **ข้อเสนอ:** Flutter → Kotlin Host ผ่าน typed platform API; Kotlin Host → Engine Service ผ่าน AIDL; Kotlin Engine Service → C++ ผ่าน JNI
- **ผลกระทบ:** FFI เป็น optional same-process adapter/test profile เท่านั้น

## ADR-004: Native ABI
- **ข้อเสนอ:** Public C ABI ใช้ opaque handles, fixed-width types, versioned structs, explicit error codes และ ownership rules
- **ผลกระทบ:** C++ implementation เปลี่ยนได้โดยไม่เผย C++ ABI ข้าม boundary

## ADR-005: Storage
- **ข้อเสนอ:** VFS จัดการเฉพาะ data namespace ของ VORTEXION ผ่าน explicit APIs และ app-private storage
- **ไม่เลือก:** process-wide PLT/GOT interception หรือ Seccomp path mapping

## ADR-006: Updates
- **ข้อเสนอ:** Binary updates ผ่าน Android package update; remote update จำกัดอยู่ที่ validated data/configuration
- **ไม่เลือก:** hot-swap `libapp.so`/`libvcore.so` เป็น baseline

## ADR-007: Full APK Virtualization
- **ข้อเสนอ:** ไม่อยู่ใน MVP; ทำ feasibility study และ capability matrix ก่อนเปิด implementation
- **ต้องพิสูจน์:** activity/service/provider/broadcast lifecycle, package/resource/classloader semantics, permissions, native libraries, process model และ Android version compatibility

## Decision Change Process
เปลี่ยน ADR ผ่าน PR แยกที่มี: context, decision, alternatives, consequences, migration impact, affected contracts, test plan และ approval จาก Architecture Owner ห้ามเปลี่ยนการตัดสินใจด้วยการแก้ implementation เงียบ ๆ


---
