# Cortex Engine

Virtual Engine ที่แยก Host UI, Android integration, IPC, Native Runtime Core,
storage และ managed guest workload ออกจากกันอย่างชัดเจน ตาม
[`docs/00_MASTER_ARCHITECTURE.md`](docs/00_MASTER_ARCHITECTURE.md)
(ต้นฉบับเต็มที่ผู้ใช้แนบเก็บไว้ที่ `docs/VORTEXION_MASTER_SPEC_FULL.md`)

> **สถานะ:** Phase 00 (docs/contracts baseline) + Phase 01 (repo skeleton +
> reproducible build) เสร็จในระดับโค้ด และมี vertical slice ของ Phase 02–04
> (Flutter host ↔ Kotlin host ↔ AIDL `:engine` service ↔ JNI ↔ `libvcore.so`)
> ที่ประกอบเป็น APK ได้ผ่าน GitHub Actions
> Phase 05–10 และ Full APK Virtualization **ยังไม่เริ่ม** — ดู
> [`docs/IMPLEMENTATION_STATUS.md`](docs/IMPLEMENTATION_STATUS.md)
> ADR-001…007 เป็น **PROPOSED** จนกว่า Architecture Owner จะอนุมัติ
> (ADR-008 ใน `docs/DECISIONS.md` บันทึกค่า toolchain/SDK ที่ใช้ชั่วคราว)

```text
HOST PROCESS (main)                          :engine PROCESS
┌──────────────────────────────┐  AIDL/    ┌──────────────────────────────┐
│ Flutter UI (Dart)            │  Binder   │ VortexEngineService (Kotlin) │
│  └─ EngineClient (channels)  │ ────────► │  └─ NativeEngine (JNI)       │
│ Kotlin MainActivity          │ ◄──────── │      └─ libvcore.so (C ABI)  │
│  └─ EngineClient (Binder)    │  events   │         Engine/Session/VFS…  │
└──────────────────────────────┘           └──────────────────────────────┘
Dart FFI ไม่ข้าม process โดยสถาปัตยกรรม (Master §4)
```

## Layout

| path | role |
|---|---|
| `apps/host/` | Flutter host app (`lib/`) + Android host (`android/`): MainActivity, EngineClient, AIDL, Engine Service, JNI bridge |
| `native/` | `libvcore.so` — public C ABI v1 (`include/vortex/`), core implementation (`src/core/`), JNI adapter (`jni/`), host unit tests (`tests/`) |
| `guest/` | Managed workload descriptor schema v1 + ตัวอย่าง (runtime adapter = Phase 07) |
| `storage/` | VFS metadata schema v1 baseline (implementation = Phase 06) |
| `docs/` | Master architecture, ADR, PR workflow, test strategy, agent handoff, contracts index, phase specs |
| `tools/` | `audit.py` (static consistency gate), native test runner, guest descriptor validator, local APK build script |

## Build

Toolchain ที่ pin ไว้ (ADR-008, PROPOSED): JDK 17, Gradle 8.11.1, AGP 8.7.3,
Kotlin 2.0.21, Flutter 3.24.5, compileSdk/targetSdk 35, minSdk 28,
NDK 27.0.12077973, ABI เริ่มต้น `arm64-v8a`

```bash
# 1) Static audit + guest descriptor (ไม่ต้องใช้ Android SDK)
python3 tools/audit.py
python3 tools/validate_guest_descriptor.py guest/manifest/examples/managed-demo.json

# 2) Native core unit tests (ต้องมี C++17 compiler เท่านั้น)
bash tools/test/run_native_tests.sh

# 3) Host APK — debug + release (ต้องมี JDK17/Flutter/SDK35/NDK27)
bash tools/build/build_host_apk.sh
# -> apps/host/android/app/build/outputs/apk/{debug,release}/app-*.apk
```

## CI — ประกอบไฟล์ผ่าน GitHub Actions

`.github/workflows/build.yml` (ตัดสินใจ 2026-12-27): ทุก push/PR รัน
`audit` → `native` (host unit tests) → `host` (`flutter analyze`, unit test,
`assembleDebug` + `assembleRelease`, verify ด้วย `apksigner`/`aapt2`) แล้ว
upload artifact **`cortex-engine-apk`** ให้ดาวน์โหลด ส่วน tag `v*`
(เช่น `v1.0.0-beta`) จะแนบ APK เข้า GitHub Release อัตโนมัติ

ข้อจำกัดของ skeleton: release APK ใน CI เซ็นด้วย debug key ของ runner
เพื่อให้ติดตั้งทดสอบได้ทันที — production signing ด้วย GitHub Secrets
เป็นงาน Phase 10 ห้าม commit keystore ลง repo

## Contracts

รายละเอียดทั้งหมดอยู่ที่ [`docs/contracts/README.md`](docs/contracts/README.md):
C ABI v1, AIDL Protocol 1, Dart channels, error codes 0–8,
event envelope และกฎ versioning — `tools/audit.py` ตรวจว่า
header / Kotlin / Dart ตรงกันทุกครั้งที่ build

## วิธีใช้งานแอป (vertical slice)

1. เปิดแอป → แตะ **Initialize** (Engine เปลี่ยนเป็น `READY`, event `ENGINE_READY` ขึ้นใน log)
2. ตั้ง session ID แล้วกด **Create → Start → Pause → Resume → Stop → Destroy**
   ทุกปุ่มแสดงผลลัพธ์เป็น error code ที่ชัดเจน เช่น `INVALID_STATE` เมื่อ pause session ที่ยัง `CREATED`
3. ออกจากแอปแล้วเปิดใหม่: engine อยู่ใน process ใหม่ (`UNINITIALIZED`) เพราะ state ในหน่วยความจำไม่คงอยู่หลัง process ถูก kill (Master §14)

## สิ่งที่ยังทำไม่ได้ (ไม่ใช่ข้อบกพร่องที่ซ่อนไว้)

- ยังไม่มี VFS runtime, guest workload execution, หรือการรัน APK ใด ๆ (Phase 06–07)
- ยังไม่มี native→AIDL event queue/backpressure แบบสมบูรณ์ (Phase 05)
- Phase 02–04 พิสูจน์บน emulator แล้ว (`emulator-5554`, 2026-12-28):
  `:engine` แยก PID, bind ครั้งแรกสำเร็จ, `libvcore.so` โหลดผ่าน,
  initialize คืน `OK` — แต่ session flow ครบวงจร, Binder-death test
  และอุปกรณ์กายภาพจริงยังต้องทดสอบต่อ (ดู `docs/IMPLEMENTATION_STATUS.md`)
