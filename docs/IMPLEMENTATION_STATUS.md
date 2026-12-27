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
| 05 | Engine/session lifecycle + event bridge | **PARTIAL (core + emulator)** | Core lifecycle + native event envelope + 46 host tests เสร็จ; บน emulator พิสูจน์ create/invalid-transition/stop/destroy + event ordering ผ่าน UI แล้ว (ภาพ 2026-12-28 03:41); **bounded event queue (256, drop-oldest) + dispatcher ใน Engine Service implement แล้ว** (`BoundedEventQueue` + unit tests) **valid cycle บนอุปกรณ์ผ่านครบแล้ว (ภาพ 2026-12-28 04:38: Events #1–7 `OK` ครบผ่าน bounded queue)** — คงเหลือ: Binder-death + Activity recreation บนอุปกรณ์, native callback→queue (PR-05.3b) และ race tests (PR-05.4) |
| 06 | VFS + metadata durability | **PARTIAL** | Workspace slice แรกใช้งานได้: ไฟล์ข้อความต่อ session ใน `:engine` (save/load/list/delete, traversal-safe, atomic write, quota 2 MiB) ที่ `SessionFileStore.kt` — ยังไม่ใช่ VFS เต็มรูปแบบ (recovery/migration และ guest API ยังไม่ทำ) |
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

### อัปเดต 2026-12-28 03:41 — session flow บนหน้าจอ (ผู้ใช้รายงานภาพล่าสุด)

Events ใน UI เรียงลำดับ 1–9 ส่งจาก Engine Service ผ่าน AIDL callback ถึง Dart สำเร็จ:

| # | Event | ผล | ตีความ |
|---|---|---|---|
| 1 | `ENGINE_READY` | `OK` | initialize ผ่าน (สอดคล้อง logcat รอบ 03:08) |
| 2 | `SESSION_CREATED id=demo-session` | `OK` | create สำเร็จ (`CREATED`) |
| 3–4 | `SESSION_PAUSED` | `INVALID_STATE` ×2 | pause ขณะ `CREATED` ถูกปฏิเสธอย่าง deterministic ตาม state machine |
| 5 | `SESSION_RUNNING` | `INVALID_STATE` | resume ขณะ `CREATED` ถูกปฏิเสธเช่นกัน |
| 6 | `SESSION_STOPPED` | `OK` | stop จาก `CREATED` → `STOPPED` สำเร็จ |
| 7 | `SESSION_STOPPED` | `INVALID_STATE` | stop ซ้ำบน `STOPPED` ถูกปฏิเสธ |
| 8 | `SESSION_DESTROYED` | `OK` | destroy สำเร็จ handle ถูกลบจาก registry |
| 9 | `SESSION_RUNNING` | `NOT_FOUND` | start/resume หลัง destroy → lookup ไม่พบ (ถูกต้อง) |

ผลลัพธ์ล่าสุดบนการ์ด: `result=NOT_FOUND (3)`, `engineState=READY`,
`sessionState=NOT_FOUND` — engine ยัง `READY` ปกติหลัง session ถูก destroy

### อัปเดต 2026-12-28 04:24 — valid cycle: RPC ตรงหมด แต่ Events ไม่มา (regression)

ผู้ใช้กดลำดับ `Initialize → Create → Start → Pause → Resume → State` (และจบด้วย
Destroy ตามเช็กลิสต์) แล้วรายงานว่า **ผลลัพธ์แต่ละขั้นตรงหมด**; ภาพหน้าจอสุดท้าย
สอดคล้อง: `OK (0)`, engine `READY`, session `NOT_FOUND` หลัง destroy —
ยืนยัน valid-cycle RPC states บนอุปกรณ์แล้ว

อย่างไรก็ตามส่วน Events ในภาพยังขึ้น `(no events yet)` — ตรวจโค้ดพบว่า
`dispatcherThread.start()` ใน `VortexEngineService.onCreate` หายไปจากไฟล์จริง
(edit รอบ bounded-queue ถูกทับหายจากการแก้ไฟล์เดียวกันแบบขนาน) thread จึงไม่เคย
เริ่มทำงาน events ค้างใน queue ไม่ถูกส่งไป Dart เลย (RPC เป็นคำตอบตรงจึงไม่กระทบ)

แก้ไขแล้ว: `ensureDispatcherRunning()` — start ใน `onCreate` และเรียกซ่อมตัวเอง
ทุก `emit()` (สร้าง thread ใหม่ถ้าตาย), เพิ่ม log `event delivered seq=…` ทุก event
และ AIDL `getEventDiagnostics()` แสดงสถานะ queue/dispatcher บนหน้าจอ
(พร้อมคืนฟิลด์ `bindError`/`nativeLoadError` ใน Dart snapshot ที่หลุดไปด้วยสาเหตุเดียวกัน)
รอติดตั้ง APK ชุดใหม่แล้วยืนยันว่า Events ขึ้นครบ `ENGINE_READY…SESSION_DESTROYED`
(ผลรอบ 04:38 อยู่ด้านล่าง)

### อัปเดต 2026-12-28 04:38 — valid cycle ผ่านครบทั้ง RPC และ Events (gate §1 PASS)

ติดตั้ง APK ชุดแก้ dispatcher (`c76e913`) แล้วกดลำดับเช็กลิสต์ข้อ 1 ครบ
(`Initialize → Create → Start → Pause → Resume → State → Stop → Destroy`);
ผู้ใช้รายงานว่า **"ครบและครบ"** และภาพหน้าจอยืนยัน Events บน UI:

| # | Event | ตีความ |
|---|---|---|
| 1 | `ENGINE_READY error=OK` | initialize |
| 2 | `SESSION_CREATED id=demo-session error=OK` | `CREATED` |
| 3 | `SESSION_RUNNING id=demo-session error=OK` | `Start`: `CREATED→RUNNING` |
| 4 | `SESSION_PAUSED id=demo-session error=OK` | `RUNNING→PAUSED` |
| 5 | `SESSION_RUNNING id=demo-session error=OK` | `Resume`: `PAUSED→RUNNING` |
| 6 | `SESSION_STOPPED id=demo-session error=OK` | `RUNNING→STOPPED` |
| 7 | `SESSION_DESTROYED id=demo-session error=OK` | destroy; การ์ดสุดท้าย `OK (0)` / `READY` / `NOT_FOUND` |

สรุป: valid cycle ผ่านครบทั้ง RPC states และ event delivery ผ่าน bounded
queue (FIFO, seq 1–7 ต่อเนื่อง ไม่มี drop) — **emulator checklist §1 PASS**
(§2 invalid transition พิสูจน์เทียบเท่าแล้วในรอบ 03:41)

ยัง**ไม่ได้**พิสูจน์ (คงสถานะ PARTIAL): Binder death + reconnect (kill engine PID),
Activity recreation, native callback→queue (PR-05.3b), race tests (PR-05.4),
และอุปกรณ์กายภาพจริง (หลักฐานทั้งหมดเป็น emulator)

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
2. ทดสอบบน emulator ส่วนที่เหลือตาม `docs/TESTING_EMULATOR.md`: ข้อ 1 valid cycle
   **PASS แล้ว (2026-12-28 04:38)**, ข้อ 2 invalid transition พิสูจน์เทียบเท่าแล้ว
   (03:41) — คงเหลือข้อ 3 Binder death (kill engine PID แล้ว `Initialize` ใหม่
   ต้อง rebind PID ใหม่โดยไม่เปิดแอปใหม่) และ Activity recreation
   โดยไม่เกิด listener ซ้ำ (ทำเมื่อสะดวก/มี adb)
3. Phase 05 PR-05.3b: ผูก native event callback (`vortex_engine_set_event_callback`)
   เข้า bounded queue เดียวกัน (contract ไม่เปลี่ยน) + race tests (PR-05.4)
4. Phase 06: VFS implementation ตาม schema ที่วางไว้ + path-safety/quota/recovery tests
