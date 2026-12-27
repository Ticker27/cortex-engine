# OPTIONAL TRACK — Full APK Virtualization Feasibility

**สถานะ:** NOT APPROVED / NOT PART OF MVP  
**เริ่มได้เมื่อ:** Managed Runtime MVP มีผลทดสอบและ Architecture Owner อนุมัติ ADR แยก

## วัตถุประสงค์
ประเมินความเป็นไปได้และต้นทุนของการรองรับ Android APK ทั่วไปแบบ virtualized โดยไม่ถือว่ากลไกบางส่วนที่ทำงานได้คือ compatibility ที่สมบูรณ์

## Workstreams ที่ต้องพิสูจน์แยกกัน
1. APK/package metadata, signing identity และ version semantics
2. Class loading, resources, assets และ native library loading
3. Activity lifecycle, task/back stack, configuration changes และ saved state
4. Service lifecycle, foreground service constraints และ notification behavior
5. ContentProvider authority, URI permissions และ process/caller semantics
6. Broadcast receivers, implicit/explicit intents และ Android 12+ restrictions ตาม target matrix
7. Runtime permissions, app ops และ permission prompts
8. PackageManager/resource resolution compatibility
9. Native code ABI, linker namespace constraints และ per-process library ownership
10. Process model, UID/security model, storage namespace และ crash recovery
11. Android API level compatibility matrix, test fixtures และ unsupported feature reporting

## PR Sequence (feasibility only)
- PR-11.1: Requirements/capability taxonomy — classify required, optional, unsupported
- PR-11.2: Compatibility spike — prove one narrowly defined vertical slice on declared API/ABI
- PR-11.3: Risk and architecture review — threat model, licensing, maintenance, OS restrictions
- PR-11.4: Go/No-Go decision — approve a separate implementation roadmap or stop

## Go/No-Go Criteria
- มี capability matrix ที่พิสูจน์ด้วย test evidence
- ระบุ Android versions/devices ที่รองรับจริง
- ระบุ limitations และ unsupported components อย่างชัดเจน
- มี security/privacy review และ maintenance cost estimate
- Architecture Owner อนุมัติแผน implementation แยก

## Guardrails
ห้ามสร้าง baseline จาก Hidden API bypass, universal Binder interception, stealth, self-modifying code หรือ global process hooks โดยไม่มีหลักฐานความจำเป็นและการอนุมัติด้านความปลอดภัย/สถาปัตยกรรม วิธีเหล่านี้ไม่ใช่ข้อกำหนดอัตโนมัติของ Full APK Virtualization
