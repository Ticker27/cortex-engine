# หยุดและประเมินโครงสร้าง — 11 ธ.ค. 2026 11:10

## ยอมรับ: การแก้วนลูปเพราะโครงสร้างไม่ตรง

ที่ผมทำมา 5 รอบ (rule count → ApplicationInfo → provider order → GET_PROVIDERS → …)
เป็นการปะทีละจุด ซึ่ง **ไม่มีทางบรรจบ** เพราะ Cortex ไม่มีชั้นสถาปัตยกรรมที่ VirtualApp มี

## หลักฐานว่าโครงสร้างไม่ตรง (ไม่ใช่การเดา)

### 1. ต้นแบบมี PMS ของตัวเอง — Cortex ไม่มี

ต้นแบบ: `root/data/app/com.miniclip.eightballpool/package.conf` = **193,000 bytes**
ถอดได้เป็น `PackageInfo` เต็ม: activities 106+ (EightBallPool, Facebook Login, Unity ads…),
providers (FirebaseInit, Vungle, Picasso…), services (Billing, MCFCM, FirebaseMessaging…),
permissions, path จริงของ APK/lib/data, version 56.34.0

Cortex: `package.conf` 12 KB / 12 ฟิลด์ (activities + providers แบบ string แบน)
**ไม่มี model ของ ActivityInfo/ProviderInfo/ServiceInfo/PermissionInfo/Signature**

### 2. Cortex ยัง proxy PMS ของ *host* ไม่ได้เป็นเจ้าของฐานข้อมูล

`PackageManagerProxy` ที่ผมเขียน ตอบเฉพาะ `getPackageInfo/ApplicationInfo/ActivityInfo/checkPermission`
ของแพ็กเกจตัวเองจาก `PackageInfo` ที่ parse จาก APK — ไม่มี:
- `queryIntentActivities`, `resolveIntent`, `resolveService`
- `getPackageInfo` สำหรับชื่อ package ที่เกมสร้างขึ้นเอง (split/alias)
- permission/signature checks ที่เกมใช้ตรวจ integrity
→ เกมที่พึ่ง PMS ตัวเองจะพังเสมอ ไม่ว่าจะเติมฟิลด์แค่ไหน

### 3. ไม่มี AMS ของตัวเอง

`Instrumentation.execStartActivity` เป็น @hide → override ไม่ได้ (build fail แล้วรอบนี้)
VirtualApp emulate AMS ด้วย `VActivityManagerService` + hook บน `ActivityThread.mH`
Cortex ยังไม่มีทั้ง handler hook และ service registry ของ activity record

### 4. ไม่มี IO redirect ระดับ process

Cortex มี inline hook 6 ตัว (`open/openat/faccessat/mkdirat/statx`)
VirtualApp hook ผ่าน `io_redirect` ครอบ `stat/lstat/access/readlink/execve/rename/unlink/inotify/…`
เกม Unity อ่าน path จำนวนมากที่ hook 6 ตัวไม่ครอบ

### 5. ไม่มี NativeLibraryHelper

ต้นแบบมี `data/app/<pkg>/lib/` (โฟลเดอร์จริง) — Cortex เพิ่งเปลี่ยนไปอ้าง platform dir
ซึ่งใช้ได้เฉพาะแอปที่ platform extract ให้แล้ว (extractNativeLibs=true)

## แผนที่ถูกต้อง (โครงสร้าง ไม่ใช่การปะ)

ต้องสร้าง 4 ชั้นนี้ตามลำดับ ก่อนแตะรายละเอียดปลีกย่อย:

| # | ชั้น | ไฟล์ใหม่ (engine/core/…/va/) | เทียบ VirtualApp |
|---|---|---|---|
| 1 | **Package model + parser + DB** | `VPackage.kt`, `VPackageParser.kt`, `VPackageManagerService.kt`, `VPackageSetting.kt` | `VPackageManagerService` |
| 2 | **PMS proxy ที่ตอบจาก DB เรา** | `VPackageManagerProxy.kt` (ทั้งหมด: query/resolve/permission/signature) | `VPackageManagerService` + `IPackageManager` hook |
| 3 | **Activity/Service/Provider lifecycle + AMS** | `VActivityManagerService.kt`, `VActivityThreadHook.kt` (hook `mH`), `VInstrumentation` | `VActivityManagerService` |
| 4 | **Native IO redirect + lib helper** | `NativeLibraryHelper.kt`, native `io_redirect.cpp` (แทน/ขยาย `jni_bridge.cpp`) | `NativeLibraryHelper`, `io_redirect` |

ขนาดงานจริง: ~4,000–6,000 บรรทัด + native hook ใหม่ + test บนเครื่อง 15–25 รอบ build
ไม่ใช่ 1–2 รอบ และควรทำเป็น Phase 1A-1…1A-4 แยกกันพร้อม exit criteria ต่อชั้น

## สิ่งที่ยังใช้ได้ (ไม่ต้องรื้อ)

- wire protocol (`VM`, `_Engine_|_init_process_`) ✅ ตรงต้นแบบ
- `uid.conf` / `user.conf` / `shared-user.conf` ✅ byte-identical
- `root/proc/<pid>/cmdline`, ไม่คัดลอก APK, slot/provider/activity components ✅
- inline hook 6 ตัว + seccomp fix ✅ (ใช้ต่อในชั้น 4)

## ต้องขอการตัดสินใจ

1. อนุมัติทำ **ชั้น 1–2 (VPackageManagerService + proxy)** เป็นหน่วยงานแรก จบพร้อม test ก่อนไปชั้น 3
2. หรือหยุดที่สถานะปัจจุบัน (wire/storage parity) แล้วปิดโครงงาน

ผมจะไม่เริ่ม build loop อีกจนได้คำตอบข้อนี้
