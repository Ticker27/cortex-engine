# Snake Reference — read-only evidence (ไม่มีไบนารี)

เอกสารอ้างอิงที่ผู้ใช้แนบเมื่อ 2026-12-28 เพื่อลดการลองผิดลองถูกในการออกแบบ
Cortex Engine โดยอ้างอิงสถาปัตยกรรมของ **Snake** (`com.snake`, "Snake Engine"
v2.2.6) ที่ทำงานได้จริงในภาคสนาม:

- `reports/SNAKE_COMPLETE_ANALYSIS.md` — เอกสารฉบับเต็มที่ผู้ใช้แนบ
  (static extraction จาก `AndroidManifest.xml`, `classes.dex`, `libapp.so`,
  `libengine.so` และภาพหน้าจอ) — SHA-256 อยู่ใน `SHA256SUMS`
- โฟลเดอร์นี้ไม่มีไฟล์ `.so`, `.dex`, `.apk` หรือ artifact ของ Snake ใด ๆ

## กฎเหล็กจากเอกสาร (ข้อ §9–§12 ของต้นฉบับ)

1. ห้าม copy, link, load, package, transplant หรือ modify ไบนารีของ Snake
2. ห้ามอ้างว่า P0–P3 = guest instance 4 ตัว — manifest พิสูจน์ได้แค่ 4 process slots
   runtime semantics (allocation/dispatch/lifecycle) ยังไม่ทราบ
3. JNI mapping ระหว่าง `com.snake.helper.Native`/`flagger` กับ `libengine.so`
   ยัง**ไม่พิสูจน์** — ห้ามเดา method mapping จากชื่อที่ obfuscate แล้ว
4. เอกสารนี้ไม่ได้รับรองการ clone และไม่ได้รับรอง Full APK Virtualization
   โดยอัตโนมัติ — เป็น evidence สำหรับการออกแบบเท่านั้น

## Snake DNA ที่เกี่ยวข้องกับ Cortex Engine ปัจจุบัน

| Snake (จากเอกสาร) | Cortex Engine ปัจจุบัน | สถานะตาม VORTEXION master spec |
|---|---|---|
| `App` แยกจาก `Entry` Activity | Flutter `MainActivity` + Kotlin host controllers | Phase 02 ✅ emulator-verified บางส่วน |
| Dart AOT (`libapp.so`) แยกจาก native | Flutter AOT host, Dart ไม่เรียก engine ข้าม process | ✅ ตาม ADR-002/003 |
| Java `Native` bridge + `JNI_OnLoad` ใน `libengine.so` | JNI `RegisterNatives` → `libvcore.so` ใน `:engine` | Phase 04 ✅ โหลด/init บน emulator แล้ว |
| 4 process slots `:p0`…`:p3` + Proxy components | ยังไม่มี (มี `:engine` เดียว + logical sessions) | ⏳ Phase 08 เป็น slot registry/adapter design |
| DaemonService + inner service | ยังไม่มี | ⏳ Phase 05 (background subsystem) |
| SystemCallProvider เป็น IPC surface | ใช้ AIDL/Binder แทน ContentProvider IPC | Phase 03 ✅ (เลือก AIDL โดยตั้งใจ) |
| ProxyVpnService | ยังไม่มี | ⏳ Phase 09 |
| Reflection (`MethodUtils`) | ไม่ใช้ — ใช้ typed contracts | ⚠️ Master spec ห้ามพึ่ง reflection/hidden API เป็นแกนหลัก |

## หมายเหตุเชิงประวัติศาสตร์

Cortex Engine ต้นฉบับ (base commit `76d7d31` ก่อน clean rewrite) ใช้สถาปัตยกรรม
ตระกูลเดียวกันกับ Snake (ProxyActivity P0–P3, DaemonService,
SystemCallProvider, ProxyVpnService, process slots) และ verify บนเครื่องจริง
ถึง B3–B5 แล้ว การตัดสินใจ clean-rewrite เป็น VORTEXION Managed Runtime
(ADR-001/005/007 ใน `docs/DECISIONS.md`) เลื่อนกลไกกลุ่ม Full APK
Virtualization ออกเป็น feasibility track แยกต่างหาก — เอกสาร Snake ฉบับนี้
จึงใช้เป็นหลักฐานสำหรับ track นั้นและการออกแบบ Phase 05/08 โดยไม่ต้อง
เริ่มการสำรวจจากศูนย์
