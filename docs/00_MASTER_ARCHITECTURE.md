> Split from `docs/VORTEXION_MASTER_SPEC_FULL.md` (ไฟล์ต้นฉบับที่ผู้ใช้แนบ 2026-12-27) โดยไม่แก้เนื้อหา

# VORTEXION — Master Architecture Specification

**เอกสาร:** VORTEXION Master Architecture  
**สถานะ:** PROPOSED BASELINE — ต้องยืนยัน ADR ก่อนเริ่ม implementation  
**เป้าหมาย:** ใช้เป็น Source of Truth สำหรับสถาปัตยกรรม, API contracts, งานของ AI Agent, PR และการทดสอบราย Phase

---

## 1. Executive Summary

VORTEXION ถูกออกแบบเป็น Virtual Engine ที่แยกความรับผิดชอบระหว่าง Host UI, Android integration, IPC, Native Runtime Core, storage และ guest workload อย่างชัดเจน ระบบเริ่มด้วย MVP แบบ Managed Runtime และวาง extension points สำหรับความสามารถขั้นสูงภายหลัง

สถาปัตยกรรมเป้าหมายหลักใช้ process boundary ดังนี้:

```text
┌───────────────────────────────────────────────────────────┐
│ HOST PROCESS (Android app main process)                   │
│ Flutter AOT UI / Dart Application Control Plane           │
│         │ Flutter Platform Channel / typed host API        │
│         ▼                                                  │
│ Kotlin Host Controller / Lifecycle / Permission Facade     │
└──────────────────────────────┬────────────────────────────┘
                               │ Binder IPC / versioned AIDL
                               ▼
┌───────────────────────────────────────────────────────────┐
│ ENGINE PROCESS (android:process=":engine")                 │
│ Kotlin Engine Service                                      │
│         │ JNI (same process only)                           │
│         ▼                                                  │
│ JNI Bridge → Versioned C ABI → libvcore.so                 │
│                           │                               │
│                           ▼                               │
│ Native Runtime / Session / VFS / Package / Diagnostics     │
│ Managed Guest Runtime (MVP: logical guest sessions)        │
└───────────────────────────────────────────────────────────┘
```

หลักสำคัญ: Dart FFI ไม่สามารถเรียก C++ object หรือ address space ใน Engine Process โดยตรงได้ เพราะ FFI ทำงานภายใน process เดียวกันเท่านั้น ใน production isolated profile ให้ Flutter ติดต่อ Kotlin Host ผ่าน typed platform API และ Kotlin Host ติดต่อ Engine Service ผ่าน AIDL/Binder ส่วน JNI เรียก Native Core ภายใน Engine Process เท่านั้น

## 2. Product Scope และข้อกำหนด

### 2.1 MVP — Managed Runtime

MVP ต้องสามารถ:
- เปิด Host Flutter Application และเชื่อมต่อ Engine Service
- ตรวจสอบ protocol/API version และ capability ที่รองรับ
- เริ่ม/หยุด Engine อย่างมี state และ error handling
- สร้าง, อ่านสถานะ, pause/resume และ destroy managed guest session
- ส่ง event จาก Engine ไป Host อย่างมีลำดับและรองรับ service disconnect
- จัดเก็บข้อมูล guest ผ่าน VFS abstraction ภายใต้ app-private storage
- เก็บ package/workload metadata ที่ VORTEXION เข้าใจ โดยไม่แอบอ้างว่าเป็น Android Package Manager
- ตรวจสอบ logging, diagnostics, persistence และ failure recovery

### 2.2 ไม่รวมใน MVP

สิ่งต่อไปนี้ไม่ใช่ baseline requirement และห้ามนำเข้ามาเป็น dependency โดยไม่มี ADR/feasibility review:
- การรับประกันรัน arbitrary third-party APK หรือ Full APK Virtualization
- การ intercept Binder ของ Android Framework แบบครอบจักรวาล
- Hidden API bypass เป็นเสาหลักของระบบ
- PLT/GOT hook หรือ process-wide I/O hook เพื่อ redirect ไฟล์ทั้งหมด
- Seccomp-BPF เพื่อทำ path remapping (Seccomp เป็น syscall filter ไม่ใช่ filesystem mapper)
- การซ่อน shared library จาก `/proc/self/maps` หรือการหลบการตรวจสอบ
- การ patch/self-modify code หรือ RWX memory workaround
- การ hot-swap `libapp.so`, `libflutter.so` หรือ `libvcore.so` ผ่าน OTA
- การใช้ Java Dynamic Proxy เพื่อดักทุก Binder/framework call

### 2.3 Full APK Virtualization — Later Track

Full APK Virtualization ต้องมี feasibility study แยกต่างหาก ครอบคลุม component lifecycle, package semantics, resources/assets, class loading, permissions, intents, providers, services, broadcasts, native libraries, process model, Android API compatibility และข้อจำกัดของ Android รุ่นเป้าหมาย การผ่าน Managed Runtime MVP ไม่ถือว่าผ่าน Full APK Virtualization

## 3. Architecture Principles

1. **One Source of Truth:** contracts และ decisions อยู่ใน `/docs`; implementation ต้องอ้างอิงเอกสารที่อนุมัติแล้ว
2. **Process-Aware Boundaries:** FFI/JNI/AIDL ใช้ตามขอบเขตที่ถูกต้อง
3. **Explicit Lifecycle:** Engine และ Session มี state machine และ transition rules
4. **Versioned Contracts:** C ABI และ IPC มี version/capability negotiation
5. **No Hidden Global Interception:** ใช้ API/VFS ที่ระบบควบคุมเอง แทน global hooks
6. **Least Privilege:** guest ได้เฉพาะ capability ที่กำหนด
7. **Test Before Merge:** PR ทุกชิ้นแนบผล build/test ตาม gate
8. **Small PRs:** แยก contract, implementation และ refactor เป็น PR ที่ตรวจสอบได้
9. **Fail Explicitly:** unsupported feature ต้องคืน error code ที่ชัดเจน ไม่ fallback แบบเงียบ
10. **No Speculative API:** Agent ห้ามแต่ง interface ที่ไม่มีใน contract

## 4. Runtime Profiles

### 4.1 Primary Production Profile — Isolated Engine

- Host process: Flutter AOT, Dart UI/Application layer, Kotlin Host Controller
- Engine process: Kotlin Service, JNI Bridge, `libvcore.so`
- Host ↔ Engine: AIDL/Binder IPC
- Kotlin ↔ C++: JNI ภายใน Engine process
- Dart ↔ Kotlin Host: typed Flutter platform API เช่น Pigeon-generated API หรือ platform channel ที่กำหนด contract ไว้
- Dart FFI: ใช้ได้เฉพาะกรณีต้องเรียก native code ใน Host process เอง หรือ test/embedded profile; ห้ามใช้เป็นช่องทางเรียก Engine process

### 4.2 Optional Development Profile — Embedded Core

ใช้ใน unit/integration test หรือเครื่องมือ benchmark เมื่อจำเป็นต้องโหลด `libvcore.so` ใน process เดียวกับ caller:

```text
Dart (Host process) → Dart FFI → C ABI → libvcore.so
```

Profile นี้เป็น adapter/test path ไม่ใช่ production path ของ isolated architecture และต้องใช้ contract C ABI เดียวกับ Engine Process เพื่อหลีกเลี่ยง API divergence

## 5. Process Model

### 5.1 Host Process

หน้าที่:
- Flutter UI และ user interaction
- Application state ที่เกี่ยวกับ UI
- ตรวจ permission ผ่าน Android public APIs
- Bind/Unbind Engine Service
- จัดการ Binder death/disconnect และ reconnect policy
- แปลง user intent เป็น typed Engine request

ห้าม:
- ถือ pointer หรือ native handle ที่เป็นของ Engine Process
- เข้าถึง Engine internal memory โดยตรง
- เขียนฐานข้อมูล/VFS ภายในของ Engine โดยข้าม Engine API

### 5.2 Engine Process

ใช้ Android component ที่ประกาศใน Manifest และ process name เช่น `:engine` ภายใต้ข้อกำหนด Android:
- เป็นเจ้าของ Native Core และ lifecycle ของ Engine
- ตรวจ protocol version, request validation และ caller permissions
- ทำงานกับ VFS, package registry, sessions และ diagnostics
- ส่ง event กลับผ่าน AIDL callback หรือ event transport ที่กำหนด
- รับมือ process restart; process state ในหน่วยความจำไม่ถือว่าคงอยู่หลังถูก OS kill

ข้อควรทราบ: `android:process=":engine"` แยก address space แต่โดยปกติยังอยู่ภายใต้ application UID เดียวกัน ไม่ใช่ security sandbox คนละ UID โดยอัตโนมัติ และ Android สามารถ reclaim/kill process ได้

### 5.3 Guest Model ใน MVP

Guest หมายถึง managed workload/session ที่ทำงานผ่าน VORTEXION runtime contract ไม่ใช่ APK Android ทั่วไป Guest อาจเริ่มต้นเป็น logical session ภายใน Engine Process ก่อน การแยก guest เป็น OS process เพิ่มเติมจะทำเมื่อมี requirement และผ่าน Phase/ADR ที่กำหนด

### 5.4 Future Guest Worker Process

หากเพิ่ม guest worker process ภายหลัง ต้องกำหนด Manifest components/process slots, Binder identity, storage boundary, lifecycle, crash recovery, resource quotas และ IPC protocol โดยไม่อ้างว่า Android อนุญาตให้สร้าง process/component แบบ arbitrary ได้ทุกแบบ

## 6. Layer Responsibilities

| Layer | Module | Responsibility | ห้ามทำ |
|---|---|---|---|
| Presentation | Flutter UI | Render UI, input, state display | เรียก Native Core implementation โดยตรงใน isolated profile |
| Application | Dart control plane | Use cases, validation ระดับ UI, host API client | เก็บ native pointer/Engine internal state |
| Android Host | Kotlin Host | Platform lifecycle, permissions, service binding | ทำ business logic ของ Native Runtime ซ้ำ |
| IPC | AIDL contracts | Typed request/response/callback, versioning | ส่ง arbitrary Java object หรือ Bundle เป็น API หลัก |
| JNI Bridge | Kotlin/JNI | Convert typed data, manage JNI references | เก็บ engine lifecycle ทั้งหมดไว้ใน JNI_OnLoad |
| Native API | C ABI | Stable boundary, opaque handles, error codes | expose C++ classes/STL types ข้าม ABI |
| Native Core | C++ | Engine/session/VFS/package/runtime logic | เรียก Android UI หรือ Flutter API โดยตรง |
| Storage | VFS | Virtual path, metadata, quota, atomic writes | global I/O hook ที่ไม่จำกัดขอบเขต |
| Guest Runtime | Managed adapter | รัน workload ตาม VORTEXION contract | อ้างว่ารัน arbitrary APK โดยไม่มี compatibility layer |
| Diagnostics | Logging/metrics | Structured logs, errors, health | เก็บ secret/token หรือข้อมูลอ่อนไหวโดยไม่จำเป็น |

## 7. Initialization and Shutdown

ลำดับเริ่มต้นที่แนะนำ:
1. Android สร้าง Engine Service ใน `:engine` เมื่อ Host bind/start ตาม service policy
2. Kotlin Service เรียก `System.loadLibrary` ตาม build/package configuration
3. `JNI_OnLoad` ทำเฉพาะ JNI registration/minimal setup เช่น `RegisterNatives` และตรวจ JNI version
4. Kotlin Service เรียก explicit `NativeEngine.initialize(config)` ผ่าน JNI
5. Native Core ตรวจ config, initialize subsystems และคืน status
6. Engine Service เปิดรับ AIDL request เมื่อพร้อม หรือรายงาน `INITIALIZING` จน `READY`
7. Host ตรวจ protocol/capability แล้วจึงเปิด use cases ที่รองรับ

Shutdown:
1. Host ส่ง shutdown request และรอผลตาม timeout
2. Engine ปฏิเสธ request ใหม่/เปลี่ยน state เป็น `STOPPING`
3. หยุด sessions, drain event queue และหยุด worker tasks
4. flush metadata/storage ตาม durability policy
5. Native Core shutdown และปล่อย resources
6. Service ตอบ completion แล้ว Host unbind ตาม lifecycle

`JNI_OnLoad` ไม่ควรทำงานหนัก, เปิด thread pool, เริ่ม runtime ทั้งระบบ หรือทำงานที่ต้องพึ่ง Android Context ซึ่งยังไม่มีในช่วง library load

## 8. Lifecycle State Machines

### 8.1 Engine State

`UNINITIALIZED → INITIALIZING → READY → STOPPING → STOPPED`

ทุก transition ที่ไม่ถูกต้องต้องคืน `INVALID_STATE` และบันทึก diagnostic event

Failure transition: จาก state ที่เริ่มทำงานแล้วไป `FAILED` เมื่อเกิด unrecoverable error; การ recover ต้องผ่าน explicit recovery/reinitialize flow ไม่ใช่เปลี่ยน state เงียบ ๆ

### 8.2 Session State

`CREATED → STARTING → RUNNING → PAUSING → PAUSED → RESUMING → RUNNING → STOPPING → STOPPED`

Failure path: `STARTING/RUNNING/... → FAILED` ตาม error classification

คำสั่ง `pause/resume/stop/destroy` ต้องมี semantics ชัดเจน, idempotency policy และ response status ที่ทดสอบได้

## 9. IPC and Native API Contracts

### 9.1 AIDL Contract

AIDL ต้องเป็น typed contract:
- `getProtocolVersion()` / `getCapabilities()`
- `getEngineStatus()`
- `initialize(config)` / `shutdown()`
- `createSession(spec)` / `startSession(id)` / `pauseSession(id)` / `resumeSession(id)` / `stopSession(id)` / `destroySession(id)`
- `registerCallback(callback)` / `unregisterCallback(callback)` หรือ callback lifecycle ที่เทียบเท่า

ใช้ structured Parcelable DTOs หรือ typed generated contracts ที่มี field semantics ชัดเจน ไม่ใช้ `Bundle` เป็น data model กลาง ไม่ส่ง raw pointers หรือ native handles ข้าม Binder

ทุก request ที่เปลี่ยน state ควรมี `requestId`/correlation ID เพื่อ trace และรองรับ duplicate handling

### 9.2 C ABI Contract

C ABI ใช้:
- opaque handles เช่น `vortex_engine_t*`, `vortex_session_t*`
- fixed-width integers และ explicit enum values
- `struct_size`/API version สำหรับ extensible structs
- error code ที่กำหนดไว้ใน header
- explicit ownership/free functions
- callback/event API ที่ระบุ thread, lifetime และ shutdown behavior

ห้าม expose C++ class, `std::string`, STL containers, exceptions หรือ compiler-specific object layout ข้าม ABI

### 9.3 JNI Contract

- JNI เป็น bridge ระหว่าง Kotlin/Java กับ C++ ภายใน process เดียว
- ใช้ `RegisterNatives` หรือ binding strategy ที่กำหนดไว้และทดสอบได้
- จัดการ local/global references, string/byte-array ownership และ exception translation
- ห้ามเก็บ `JNIEnv*` ข้าม thread; แต่ละ native thread ต้อง attach/detach ตาม lifecycle ที่ถูกต้อง
- callback กลับ JVM ต้องตรวจ shutdown และ object reference lifetime

### 9.4 Dart/Flutter Contract

ใน isolated profile:
- Dart คุยกับ Kotlin Host ผ่าน typed platform API
- event stream มี sequence/correlation ID และ reconnect behavior
- ถ้าใช้ Pigeon ให้ generated code ถูก commit หรือสร้างซ้ำได้ตาม repository policy
- Dart FFI ไม่ข้าม process; ใช้เฉพาะ native library ใน process เดียวกัน

## 10. Event Model

Event envelope ขั้นต่ำ:
- `protocolVersion`
- `eventId` หรือ monotonic `sequence`
- `requestId` เมื่อเป็นผลจาก request
- `sessionId` เมื่อ event เกี่ยวกับ session
- `eventType`
- `timestampMonotonic` (พร้อม wall-clock เฉพาะกรณีต้องแสดงผล)
- `payload` ที่ typed และ versioned

ต้องกำหนด queue capacity, backpressure/drop policy, callback unregister, service death behavior และ stale event handling

ห้ามเรียก Dart callback หลัง Isolate/NativeCallable ถูก dispose หรือ Engine shutdown แล้ว NativeCallable listener/`Dart_PostCObject` ต้องใช้พร้อม lifecycle/port validation และทดสอบ race conditions

## 11. Virtual File System (VFS)

### 11.1 เป้าหมาย

VFS จัดการเฉพาะไฟล์/namespace ที่ VORTEXION เป็นเจ้าของ ไม่พยายาม redirect การเข้าถึงไฟล์ทั้งหมดของ Android process

### 11.2 ขอบเขต MVP
- logical root ต่อ guest/session
- normalized virtual path และ path traversal protection
- mapping จาก virtual path ไป app-private storage location
- metadata index ที่มี version/schema
- quota/available-space checks
- atomic write/rename และ crash-safe metadata update
- explicit read/write/list/delete operations ผ่าน VFS API

### 11.3 ห้ามใช้เป็น core dependency
- PLT/GOT hooks เพื่อดักทุก file operation
- Seccomp-BPF เป็น path mapper
- Hidden API เพื่อเข้าถึง private filesystem internals

### 11.4 Data Integrity
- ตรวจ `..`, absolute path escape, symlink policy และ Unicode normalization policy
- ใช้ temp-write + fsync/atomic rename ตาม platform capability
- metadata recovery เมื่อ index กับ filesystem ไม่ตรงกัน
- test quota, corruption, interrupted write, concurrent access และ permission failure

## 12. Managed Package and Guest Model

MVP มี VORTEXION workload descriptor ไม่ใช่ Android APK parser เต็มรูปแบบ Descriptor ควรมี:
- package/workload ID และ version
- entry point ตาม runtime contract
- declared capabilities/permissions
- resource limits (เมื่อ implementation รองรับ)
- storage namespace ID
- manifest/schema version

Package Registry ต้อง validate descriptor, detect duplicate ID, enforce version policy และ return structured error

## 13. Security Model

- แยก trust boundary ระหว่าง Flutter UI, Host Controller, Engine Service และ Guest workload
- ตรวจ input ทุกครั้งที่ผ่าน Binder/JNI/C ABI
- ใช้ capability allowlist; deny by default
- ใช้ app-private storage สำหรับ MVP
- ไม่ถือ process separation ภายใต้ UID เดียวกันเป็น security boundary สมบูรณ์
- log ต้อง redact token, secrets และ private content
- จำกัด request size, event queue, storage quota และ concurrent sessions
- validate caller identity/permissions ตาม public Android APIs และ application design
- ใช้ signed app/package distribution ตามกลไก Android ปกติ

## 14. Reliability and Recovery

ต้องรองรับ:
- Engine Service process death และ Binder death notification
- Host recreation/configuration change โดยไม่สร้าง session ซ้ำโดยไม่ตั้งใจ
- reconnect + protocol renegotiation
- stale handles/invalid session ID
- duplicate request และ request timeout
- interrupted storage operation และ metadata reconciliation
- Engine restart โดยคืนเฉพาะ state ที่ persist ไว้ตาม policy

อย่ารับประกันว่าหน่วยความจำใน Engine Process จะคงอยู่หลัง process ถูก kill; durable state ต้องอยู่ใน storage ที่ออกแบบไว้

## 15. Update Strategy

- Binary update (`libapp.so`, `libflutter.so`, `libvcore.so`, Kotlin code) ใช้ Android application/package update ตามปกติ
- Runtime configuration/rules ที่เป็น data เท่านั้นอาจอัปเดตแยกได้ เมื่อมี schema version, signature/verification, rollback และ validation
- ห้ามออกแบบ OTA ที่ hot-swap AOT snapshot หรือ native library ขณะ process ทำงานเป็น baseline
- Plugin code loading ต้องเป็น ADR และ threat-model review แยกต่างหาก; MVP ใช้ compiled-in/registered modules

## 16. Observability

Minimum diagnostic fields:
- timestamp, process, thread, component, level
- engine/session ID (opaque, non-sensitive)
- requestId/eventId
- errorCode และ failure stage
- protocol/API version

ต้องกำหนด log levels, retention, export policy และ redaction rules ห้าม log full guest files, authentication secrets หรือ personal data โดยไม่จำเป็น

## 17. Proposed Repository Structure

```text
VORTEXION/
├── README.md
├── docs/
│   ├── 00_MASTER_ARCHITECTURE.md
│   ├── DECISIONS.md
│   ├── PR_WORKFLOW.md
│   ├── TEST_STRATEGY.md
│   ├── AGENT_HANDOFF.md
│   ├── phases/
│   └── contracts/
├── apps/
│   └── host/
│       ├── flutter/
│       │   └── lib/{app,features,application,platform,eventing}/
│       └── android/
│           └── app/src/main/{kotlin,aidl,res}/
├── native/
│   ├── include/vortex/{vortex_api.h,vortex_types.h,vortex_events.h}
│   ├── src/{core,runtime,session,storage,vfs,package,process,diagnostics}/
│   ├── jni/
│   └── tests/{unit,integration}/
├── guest/
│   ├── api/
│   ├── manifest/
│   ├── registry/
│   └── runtime_adapter/
├── storage/
│   ├── schema/
│   ├── migration/
│   └── test_fixtures/
├── tools/{build,test,format,lint}/
└── tests/{android,integration,contract,performance,compatibility}/
```

โครงสร้างนี้เป็น logical target; Phase 01 อาจสร้างเฉพาะ directory ที่จำเป็นต่อ build จริง ห้ามสร้างไฟล์เปล่าจำนวนมากโดยไม่มี consumer

## 18. File Ownership Matrix

| Area | Primary owner | May edit | Must not edit without coordination |
|---|---|---|---|
| `/docs/` | Architecture Agent | ADR/spec/phase docs | Approved contract meaning |
| `/apps/host/flutter/` | Flutter Agent | UI/use case/platform client | AIDL/C ABI definitions |
| `/apps/host/android/` | Android Agent | Service, lifecycle, IPC client | Native Core internals |
| `/native/include/` | Contract Owner | public C headers | silently breaking ABI |
| `/native/src/` | Native Agent | C++ implementation | public headers without contract PR |
| `/native/jni/` | Bridge Agent | JNI adapter | lifecycle policy without ADR |
| `/guest/` | Runtime Agent | managed guest contract/runtime | arbitrary APK claims |
| `/storage/` | Storage Agent | VFS schema/migrations | cross-layer storage semantics without approval |
| `/tests/` | QA Agent + module owners | tests/fixtures | weaken assertions to pass build |

## 19. Phase and PR Sequence

| Phase | Outcome | Principal PRs | Exit Gate |
|---|---|---|---|
| 00 | Scope, ADR, contracts baseline | PR-00.1–00.3 | ADR accepted, no unresolved blocking contradiction |
| 01 | Reproducible repository/build skeleton | PR-01.1–01.3 | clean build + baseline tests |
| 02 | Flutter Host + Kotlin Host | PR-02.1–02.3 | app launches, typed host bridge passes |
| 03 | Isolated Engine Service + AIDL | PR-03.1–03.3 | bind/status/callback/disconnect tests pass |
| 04 | C ABI + JNI + `libvcore.so` | PR-04.1–04.4 | ABI/JNI contract tests pass in Engine process |
| 05 | Engine lifecycle/session/event model | PR-05.1–05.4 | lifecycle and race tests pass |
| 06 | VFS and metadata durability | PR-06.1–06.4 | path safety, quota, recovery tests pass |
| 07 | Managed package registry/guest sessions | PR-07.1–07.4 | managed workload flow passes end-to-end |
| 08 | Guest worker isolation/compatibility extension | PR-08.1–08.4 | only approved capability matrix is claimed |
| 09 | Security, reliability, performance | PR-09.1–09.4 | threat/recovery/perf gates pass |
| 10 | Release, migration, operations | PR-10.1–10.4 | release candidate checklist passes |

## 20. Global Definition of Done

ทุก PR ต้อง:
- อ้างอิง Phase/Requirement/ADR ที่เกี่ยวข้อง
- มีขอบเขตและ file ownership ชัดเจน
- ไม่แก้ไฟล์นอกขอบเขตโดยไม่บันทึกเหตุผล
- เพิ่ม/ปรับ tests ตาม behavior ที่เปลี่ยน
- ผ่าน formatter, linter, compile, unit และ integration tests ที่เกี่ยวข้อง
- ระบุ test command, environment, device/API level และผลจริง
- อัปเดต docs/contracts เมื่อ behavior/API เปลี่ยน
- ไม่มี TODO ที่ซ่อนการทำงานที่จำเป็นต่อ acceptance criteria
- ไม่มี logging ของ secret หรือการใช้ unsupported hook/bypass เป็น dependency
- ผ่าน reviewer ของ layer และ contract owner เมื่อกระทบ cross-layer API

---

## 21. Unresolved Decisions — Must Close Before Relevant Phase

- Android minimum/target SDK และ Flutter/NDK/Kotlin/Gradle versions
- App ID/package namespace และ supported ABIs (เช่น arm64-v8a ก่อน)
- persistence engine/schema choice
- callback/event transport strategy และ backpressure policy
- managed guest workload format และ entry-point contract
- concurrency limits และ resource budget
- guest worker process necessity and trust model
- Full APK Virtualization feasibility and legal/security constraints

ห้าม Agent เดาค่าเหล่านี้แล้วทำให้เป็นสถาปัตยกรรมถาวร ให้สร้าง ADR/assumption record ก่อน


---
