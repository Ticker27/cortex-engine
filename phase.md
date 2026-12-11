# โครงสร้างหลัก 1–5 — สถานะหลังพอร์ต (11 ธ.ค. 2026)

HEAD `8c55e5d` · APK `8899c8b7…e779` · build CI `48715208240` success · `audit: clean`

## 1. FileProvider ×2 — ✅ พอร์ตและติดตั้งจริง

`engine/stub/.../FileProviders.kt` — `BaseFileProvider` (abstract) + `AppFileProvider` + `HelperFileProvider`
authority ตรงต้นแบบ: `<pkg>.fileprovider` และ `<pkg>.helper.FileProvider`, `grantUriPermissions`, ไม่ exported

ยืนยันบนเครื่อง:
```
com.cortex/.engine.stub.AppFileProvider     authority com.cortex.fileprovider
com.cortex/.engine.stub.HelperFileProvider  authority com.cortex.helper.FileProvider
```

## 2. MainActivity attributes — ✅

เพิ่ม `android:screenOrientation="portrait"` (ต้นแบบ `com.Entry` orientation=1)
`launchMode="singleTop"`, `theme=NormalTheme` มีอยู่แล้ว = เทียบเท่า `LaunchTheme`/`NormalTheme` ของ Flutter host

## 3. extractNativeLibs — ✅ ตรงต้นแบบอยู่แล้ว

host manifest: `android:extractNativeLibs="false"` (ต้นแบบก็ `false`)

## 4. Assets — ✅ พอร์ตเข้า host

คัดลอกจาก APK ต้นแบบเข้า `host/assets/` และลงทะเบียนใน `pubspec.yaml`:

| ไฟล์ | ขนาด |
|---|---:|
| `fonts/fa-light-300.woff` | 356,840 |
| `fonts/fa-regular-400.woff` | 329,884 |
| `fonts/fa-solid-900.woff` | 279,576 |
| `fonts/slick.ttf` | 62,036 |
| `shaders/ink_sparkle.frag` | 17,304 |
| `NOTICES.Z` | 85,609 |
| `assets/{discord,facebook,link,telegram,whatsapp}.svg` | 884 / 809 / 2,331 / 1,055 / 1,314 |

⚠️ `slick.ttf` เป็นฟอนต์เชิงพาณิชย์ของต้นแบบ — ถ้าไม่ต้องการความเสี่ยงด้านลิขสิทธิ์ให้ถอดออกจาก pubspec

## 5. VA core (ชั้น PMS) — 🟡 slice แรกเสร็จ ทำงานจริง

ไฟล์ใหม่ `engine/core/.../va/`:
- `VPackageRecord.kt` — model: activities/services/providers/receivers + `toPackageInfo()`
- `VPackageParser.kt` — parse APK ด้วย `GET_ACTIVITIES|SERVICES|PROVIDERS|RECEIVERS|META_DATA`
- `VPackageManagerService.kt` — registry + `packageInfoFor(flags)`, `resolve()`, `queryActivities()`

ต่อสาย: `ClientBootstrap` → `VPackageManagerService.install()` หลัง `GuestAppInfo` → `PackageManagerProxy` ตอบจาก VPMS

**ยืนยันบนเครื่อง (สำคัญ):**
```
I/Cortex.VPackageParser: parsed com.miniclip.eightballpool:
    activities=106 services=20 providers=16 receivers=22
I/Cortex.VPMS: installed com.miniclip.eightballpool v56.34.0 (a=106 s=20 p=16 r=22)
I/Cortex.GuestProviders: providers started: 13/16
    IronsourceLifecycleProvider / LevelPlayActivityLifecycleProvider /
    PicassoProvider / BigoAdsProvider / MBComponentLifecycleProvider …
```

## ยังค้าง (บล็อกเกอร์เดียวที่เหลือของ 8 Ball)

```
E/Cortex.GuestApp: Application.onCreate failed
java.lang.NoClassDefFoundError: iOAjL0.iZXkq4.y0ydL2.nSHC76
  at …EightBallPoolApplication.onCreate(EightBallPoolApplication.java:24)
```

`nSHC76` เคยล้มด้วย `UnsatisfiedLinkError` — ตอนนี้ static init ล้มไปแล้วและ JVM cache ผลไว้
แปลว่า **lib ของเกมยังไม่ถูก map** ก่อนคลาสนั้นถูก init

การค้นหา: เกมมี 17 dex; `System.loadLibrary` ปรากฏใน 6 dex แต่ชื่อ lib ถูกสร้างจาก byte array
(obfuscate) — ต้อง trace `com.miniclip.eightballpool.EightBallPoolApplication.<clinit>`/`onCreate`
ด้วย androguard บน dex ของเกมโดยตรง (ไม่ใช่ dex ของ engine) แล้วจึง preload เฉพาะ lib ที่ระบุ

## ขั้นต่อไปตามลำดับ (ไม่วนแก้เดา)

1. Trace `EightBallPoolApplication` + คลาส `acLyO1`/`nSHC76` ใน dex ของเกม → ได้ชื่อ lib จริง
2. `VActivityManagerService` + hook `ActivityThread.mH` (ชั้น AMS ที่ยังไม่มี)
3. ขยาย `package.conf` v3: เก็บ component attrs (exported/process/authority/intent-filter) ให้ครบเท่า `PackageInfo` ของต้นแบบ (193 KB)
