# Cortex Engine Implementation Status

อัปเดตล่าสุด: 2026-12-27 (clean rewrite ตาม master spec VORTEXION;
เปลี่ยนชื่อผลิตภัณฑ์เป็น **Cortex Engine**, package `com.cortex`, เวอร์ชัน
**1.0.0-beta** ตามการตัดสินใจของผู้ใช้ — Actions แบบ artifact + release on tag `v*`)

## Phase gates

| Phase | Scope | Status | Evidence |
|---|---|---|---|
| 00 | Governance, ADR baseline, contracts index | **PASS (docs)** | สเปกต้นฉบับแยกเป็น `00_MASTER_ARCHITECTURE.md`, `DECISIONS.md`, `PR_WORKFLOW.md`, `TEST_STRATEGY.md`, `AGENT_HANDOFF.md`, `phases/`, `contracts/README.md` — ADR-001…007 ยัง PROPOSED รอ Architecture Owner อนุมัติ |
| 01 | Repo skeleton + reproducible build | **PASS (local + CI)** | `tools/audit.py` PASS; `bash tools/test/run_native_tests.sh` → 46 checks, 0 failures; GitHub Actions ผ่านครบ (audit → native → analyze → unit tests → debug/release APK → verify → artifact) ดูหลักฐานด้านล่าง |
| 02 | Flutter Host + Kotlin Host Controller | **PARTIAL** | Flutter shell + typed channel implemented; ยังไม่มี device test / Activity recreation test |
| 03 | Isolated Engine Service + AIDL | **PARTIAL** | `:engine` service, AIDL typed contract, Binder client + death handling implemented; ยังไม่มีหลักฐาน PID ต่างกันบนเครื่องจริง — **device bug 2026-12-27:** ผู้ใช้ติดตั้งแล้วเห็น `UNAVAILABLE (bind timeout)`; แก้แล้วในรอบถัดไป (กัน native load พัง process + rebind หลังหลุด + diagnostics บน UI) รอติดตั้งซ้ำบนเครื่องจริงเพื่อยืนยัน |
| 04 | C ABI + JNI + `libvcore.so` | **PARTIAL (emulator-verified)** | `libvcore.so` โหลดจาก `base.apk!/lib/arm64-v8a/` บน emulator สำเร็จ (`nativeLoadError=null`, JNI_OnLoad/RegisterNatives ผ่าน) และ `initialize` คืน `OK` ผ่าน JNI จริง; session operations ผ่าน JNI ยังต้องพิสูจน์ครบวงจร |
| 05 | Engine/session lifecycle + event bridge | **PARTIAL (core + emulator)** | Core lifecycle + native event envelope + 46 host tests เสร็จ; บน emulator พิสูจน์ create/invalid-transition/stop/destroy + event ordering ผ่าน UI แล้ว (ภาพ 2026-12-28 03:41); **bounded event queue (256, drop-oldest) + dispatcher ใน Engine Service implement แล้ว** (`BoundedEventQueue` + unit tests) รอ CI/อุปกรณ์ยืนยัน — valid `RUNNING→PAUSED→RUNNING` cycle บนอุปกรณ์ (เช็กลิสต์ที่ `docs/TESTING_EMULATOR.md`), native callback→queue (PR-05.3b) และ race tests ตาม PR-05.4 ยังไม่ทำ |
| 06 | VFS + metadata durability | **NOT STARTED** | มีเฉพาะ schema baseline ที่ `storage/schema/` |
| 07 | Managed package registry/guest | **NOT STARTED** | มีเฉพาะ descriptor schema + validator ที่ `guest/manifest/` (validate ตัวอย่างผ่าน) |
| 08–10 | Isolation, hardening, release eng. | **NOT STARTED** | โปรดอ่าน `docs/phases/phase-08…10-*.md` ประกอบ |
| Optional | Full APK Virtualization feasibility | **NOT APPROVED** | ไม่ใช่ MVP (ADR-007) |

## Test evidence (local, 2026-12-27)

```bash
$ python3 tools/audit.py
AUDIT PASS

$ bash tools/test/run_native_tests.sh
vortex_core_tests: 46 checks, 0 failures

$ python3 tools/validate_guest_descriptor.py guest/manifest/examples/managed-demo.json
PASS guest/manifest/examples/managed-demo.json
```

Environment: โฮสต์ sandbox (Linux, `g++` 12.2, Python 3) — ไม่มี JDK/Flutter/Android SDK
ในเครื่องนี้ ดังนั้น Kotlin/Dart/Android compile ได้รับการตรวจสอบผ่าน
GitHub Actions job `host` เท่านั้น และ **ยังไม่มี on-device evidence**

CI evidence (GitHub Actions run 52106366381, commit `052c89c`, 2026-12-27):

```text
✓ static consistency audit (tools/audit.py)
✓ native core unit tests (host) (46 checks)
✓ flutter host apk: pub get + flutter analyze, gradle wrapper,
  :app:testDebugUnitTest, assembleDebug, assembleRelease (arm64 AOT),
  apksigner verify + aapt2 badging (package com.cortex,
  minSdk 28, targetSdk 35, native-code arm64-v8a),
  upload-artifact cortex-engine-apk (44,612,590 bytes)
```

หมายเหตุ: ระหว่างทาง CI พบและแก้ AGP 8.7 CMake DSL สองครั้ง
(`path` ต้องอยู่ที่ module-level `android.externalNativeBuild`) — ดู git history ประกอบ

## Device/emulator evidence — 2026-12-28 (ผู้ใช้รายงาน)

- Package `com.cortex` (v1.0.0-beta), device `emulator-5554`, capture time
  2026-12-28 03:08, locale `th-TH`, targetSdk 35
- Main process PID **26533**, Engine process (`:engine`) PID **26636** —
  คนละ process จริงตาม Phase 03 exit gate ย่อย

| Check | Result (logcat tag `Cortex Engine`) |
|---|---|
| Service created | `engine service created pid=26636 nativeLoadError=null` |
| Native load | `Load .../base.apk!/lib/arm64-v8a/libvcore.so using class loader ns clns-10` — โหลดผ่าน, `JNI_OnLoad`/RegisterNatives ทำงานบนอุปกรณ์ |
| Bind | `bind requested attempt=1` → `connected to engine service: ComponentInfo{com.cortex/com.cortex.engine.VortexEngineService}` → `callback registered, total=1` |
| Initialize | `initialize rc=OK loadError=null` |

Warnings ที่พบและประเมินแล้วว่าไม่กระทบฟังก์ชัน:

- `MiuiPreloadClassImpl: invoke error` — vendor-specific preload fallback ของ image emulator ไม่เกี่ยวกับโค้ดเรา
- `Lock verification: withNative ... may run slower due to non-optimized dex code`
  — ART lock-verification fallback จาก inline `synchronized` ใน `withNative`;
  ผลกระทบด้านประสิทธิภาพเท่านั้น ให้ติดตามในงาน Phase 05/perf หากวัดแล้วจำเป็น
- `Access denied: vendor.boostfwk.frameprefetcher` / `vendor.migl.debug` —
  vendor properties ที่ emulator จำกัดสิทธิ์ ไม่เกี่ยวกับแอป

ยัง**ไม่ได้**พิสูจน์ในรอบนี้ (คงสถานะ PARTIAL): session flow ครบวงจรผ่าน UI/JNI
(create→start→pause→resume→stop→destroy), invalid transition ผ่าน UI,
Binder death + reconnect (kill engine PID), Activity recreation,
และอุปกรณ์กายภาพจริง (รอบนี้เป็น emulator)

## Known limitations

- Kernel lifecycle ของ native core เป็น synchronous ทั้งหมด (INITIALIZING/STOPPING
  เป็น transient states) — เหมาะกับ skeleton, ไม่ใช่ thread model สุดท้ายของ Phase 05
- IPC events สร้างโดย Engine Service หลังแต่ละ operation; native event callback
  มี contract และเทสต์ในระดับ core แล้ว แต่ยังไม่ถูกลิงก์เข้า AIDL queue
- `vortex_session_destroy` จาก caller ภายนอกจะ use-after-free หาก caller ละเมิด
  ownership ที่ระบุใน header — JNI layer เป็นผู้ถือกฎนี้และไม่ destroy ซ้ำ
- Release artifact ของ CI เซ็นด้วย debug key (skeleton เท่านั้น); production
  signing เป็น Phase 10
- `minSdk 28 / targetSdk 35 / arm64-v8a` เป็นค่าเริ่มต้นที่บันทึกไว้ใน ADR-008
  (PROPOSED) ห้ามถือเป็นข้อสรุปถาวรก่อน Architecture Owner ยืนยัน

## Next steps (ตามลำดับ Phase ในสเปก)

1. เจ้าของโครงการยืนยัน ADR-001…008 (โดยเฉพาะ SDK/ABI ใน ADR-008)
2. ทดสอบบน emulator/เครื่องจริงส่วนที่เหลือจากหลักฐาน 2026-12-28:
   valid cycle บนอุปกรณ์ — `Create → Start (RUNNING) → Pause (PAUSED) →
   Resume (RUNNING) → State → Stop → Destroy` (รอบ 03:41 ผู้ใช้กด Pause/Resume
   ก่อน Start จึงได้ `INVALID_STATE` แทน ซึ่งถูกต้องแต่ยังไม่ครอบคลุม valid cycle),
   Binder death (kill engine PID แล้ว Initialize ใหม่ต้อง rebind PID ใหม่),
   และ Activity recreation โดยไม่เกิด listener ซ้ำ
3. เปิด Phase 05 PR-05.3: ผูก native event callback → bounded AIDL queue
   พร้อม backpressure policy และ race tests
4. Phase 06: VFS implementation ตาม schema ที่วางไว้ + path-safety/quota/recovery tests
