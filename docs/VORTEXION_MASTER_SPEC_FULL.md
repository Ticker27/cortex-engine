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

# VORTEXION — Pull Request Workflow

## 1. เป้าหมาย
ทุก Phase ส่งมอบผ่าน PR ที่เล็ก ตรวจสอบได้ ทดสอบได้ และย้อนกลับได้ ไม่รวมงานหลาย subsystem ใน PR เดียวโดยไม่มีเหตุผล

## 2. Branch Naming
- Phase: `phase/00-architecture-baseline`
- Feature: `feature/05-session-lifecycle`
- Fix: `fix/06-vfs-path-normalization`
- Contract: `contract/04-c-abi-v1`
- Test: `test/05-session-race-cases`
- Docs: `docs/phase-07-managed-runtime`

## 3. PR Granularity
- หนึ่ง PR ควรตอบโจทย์ behavior หรือ contract หนึ่งเรื่อง
- Contract change ต้องมาก่อน implementation ที่พึ่ง contract ใหม่
- ห้ามรวม refactor ใหญ่กับ feature ใหม่ใน PR เดียว เว้นแต่จำเป็นและมีเหตุผลชัดเจน
- ถ้ามี shared file conflict ให้แบ่งงานตาม ownership แล้วรวมผ่าน PR ตามลำดับ

## 4. Required PR Content
ทุก PR ต้องระบุ:
1. Phase / PR ID / requirement / ADR ที่เกี่ยวข้อง
2. Scope และ non-goals
3. Files changed และ file owner
4. API/contract changes (หรือระบุว่าไม่มี)
5. Build/test commands ที่รันจริง
6. Test results พร้อม environment/device/API level
7. Risks, limitations และ rollback plan
8. Screenshots/log excerpts เมื่อจำเป็น โดย redact secrets

## 5. Review Rules
- Module owner review implementation
- Contract owner review public C ABI, AIDL, generated platform API หรือ schema
- Architecture Owner review cross-process/cross-layer change และ ADR
- QA review test coverage และ acceptance criteria
- ผู้เขียน PR ห้ามเป็นผู้อนุมัติแต่เพียงผู้เดียวใน breaking contract change

## 6. Merge Gates
ห้าม merge เมื่อ:
- build ไม่ผ่าน หรือ test ที่กำหนดไม่ผ่าน
- มี public API ที่ไม่มี version/contract documentation
- มี data race/lifecycle issue ที่ยังไม่ได้ประเมิน
- มีไฟล์นอก ownership scope โดยไม่มีเหตุผล
- มี unsupported Android API/hook/bypass เป็น dependency โดยไม่มี approved ADR
- มี TODO/FIXME ที่ทำให้ acceptance criteria ยังไม่ครบ
- รายงานผลทดสอบไม่ได้ระบุคำสั่งและ environment

## 7. Local-first Delivery
ช่วง Phase 00–01 อนุญาตให้ใช้ local reproducible scripts เป็น gate ก่อนเปิด CI pipeline เต็มรูปแบบ แต่คำสั่ง build/test ต้อง commit ไว้ใน repository และรันซ้ำได้ เมื่อเริ่ม PR ต่อเนื่อง/หลาย Agent ให้เพิ่ม CI ใน Phase ที่กำหนดโดยไม่ทำให้ GitHub Actions เป็นข้อบังคับที่ไม่จำเป็นตั้งแต่วันแรก

## 8. Sequential Phase Policy
- Phase N ต้องผ่าน Exit Gate ก่อนเปิดงานที่พึ่งพา Phase N+1
- ทำ PR ภายใน Phase ตาม dependency order
- ถ้า test พบ defect ให้เปิด fix PR ที่อ้างอิง PR ต้นเหตุ
- ห้ามรวม PR ที่ยังไม่ผ่าน tests ด้วยเหตุผลว่า “จะซ่อมทีหลัง”

## 9. PR Status Labels
`draft`, `ready-for-review`, `contract-change`, `needs-tests`, `blocked`, `approved`, `merged`

## 10. Revert and Migration
ทุก PR ที่แตะ persistent schema, ABI, AIDL หรือ on-disk format ต้องมี migration/compatibility/rollback note ก่อน merge ห้ามใช้ destructive migration โดยไม่มี backup/recovery strategy


---

# VORTEXION — Test Strategy and Quality Gates

## 1. Test Pyramid

1. **Static checks:** formatting, lint, compiler warnings, API/header checks
2. **Unit tests:** pure Dart/Kotlin/C++ logic
3. **Contract tests:** C ABI, AIDL DTO semantics, event schema, error mapping
4. **Integration tests:** JNI ↔ Native Core, Host ↔ Engine Binder, VFS ↔ filesystem
5. **Android instrumentation:** service lifecycle, process death, permission, app lifecycle
6. **End-to-end:** Host launches Engine, creates managed session, handles events, stops session
7. **Stress/reliability:** repeated start/stop, concurrent requests, callback teardown, storage interruption
8. **Performance:** startup latency, IPC latency, memory footprint, VFS throughput, event backlog

## 2. Test Environment Record
ทุกผล test ต้องระบุ:
- commit SHA / PR ID
- OS/host OS and toolchain versions
- Flutter, Dart, Kotlin, Gradle, AGP, NDK, CMake versions
- Android API level, emulator/device, ABI
- exact command and exit status
- test count/pass/fail/skipped
- logs/artifacts path (ไม่มี secret)

## 3. Per-Layer Expectations

### Flutter/Dart
- use-case state transitions
- platform API serialization/deserialization
- event ordering and reconnect
- disposed widget/isolate must not receive late events

### Kotlin/Android
- service bind/unbind and repeated bind
- Binder death and reconnect
- permission/caller validation
- Activity recreation/background/foreground lifecycle
- service process restart

### JNI/C++
- ABI version and invalid input
- handle lifetime/double free/stale handle
- JNI local/global reference correctness
- exception translation
- native thread attach/detach
- ASan/UBSan where supported by the chosen NDK/device configuration

### VFS
- path traversal and normalization
- quota and no-space error
- atomic write and interrupted write recovery
- metadata/filesystem mismatch reconciliation
- concurrent read/write/delete behavior

### Guest Runtime
- invalid manifest/schema
- duplicate ID/version policy
- capability denial
- start/pause/resume/stop/destroy
- guest crash/failure propagation

## 4. Phase Gates
- Phase 00: requirement/decision consistency review
- Phase 01: clean checkout build succeeds reproducibly
- Phase 02: Flutter app launches and typed Host API test passes
- Phase 03: Host binds Engine in separate process; callback and Binder death test pass
- Phase 04: JNI loads `libvcore.so` in Engine process; C ABI smoke/contract tests pass
- Phase 05: all valid/invalid lifecycle transitions and shutdown races pass
- Phase 06: VFS security, durability, quota, migration tests pass
- Phase 07: managed workload end-to-end flow passes
- Phase 08: approved process/compatibility cases pass on declared matrix
- Phase 09: threat, recovery, stress and performance thresholds meet approved budgets
- Phase 10: release/migration/rollback checklist complete

## 5. Test Quality Rules
- Test expected behavior, not internal implementation detail unless testing a contract
- Never weaken/remove an assertion simply to make a PR green
- Every bug fix adds a regression test where feasible
- Negative-path tests are mandatory for IPC/native boundaries
- No test may depend on network unless explicitly classified as an external integration test
- Flaky tests must be tracked and fixed; do not hide them with broad retries

## 6. Performance Baselines
Do not invent numeric thresholds before target devices and product constraints are agreed. Phase 00 records target device class and initial budget proposal; Phase 09 measures baseline and obtains approval for numerical thresholds. Report median and p95 where meaningful, along with sample size and device conditions.


---

# VORTEXION — AI Agent Handoff and Work Rules

## 1. Source of Truth Order
1. Approved ADRs
2. Approved public contracts (`docs/contracts`, C headers, AIDL schema)
3. Master Architecture
4. Phase specification and PR acceptance criteria
5. Existing implementation and tests

ถ้าเอกสารขัดแย้งกัน Agent ต้องหยุดจุดที่ขัดแย้งและรายงาน ห้ามเลือกตีความเองหรือเปลี่ยน source of truth โดยพลการ

## 2. Mandatory Task Packet
ก่อนเริ่มงาน Agent ต้องได้รับ:
- Phase ID และ PR ID
- objective / in-scope / out-of-scope
- allowed files และ file owner
- dependency PRs/contract versions
- exact acceptance criteria
- test commands and required environment
- interfaces ที่ต้องใช้ (อ้างอิงไฟล์/เวอร์ชัน)

## 3. Prohibited Behaviors
- ห้ามสร้างชื่อ API, class, field, enum หรือ error code ที่ไม่มีใน contract โดยไม่เสนอ contract PR
- ห้ามเปลี่ยน public API หรือ schema แบบ backward-incompatible ใน implementation PR
- ห้ามเพิ่ม Hidden API bypass, Binder interception, system-wide hooks, stealth behavior หรือ self-modifying code เป็นวิธีแก้ปัญหาโดยไม่ผ่าน security/architecture review
- ห้ามอ้างว่า arbitrary APK support ทำงานแล้วจากการเปิด Activity/โหลด APK ได้เพียงบางส่วน
- ห้ามนำ dependency ใหม่เข้ามาโดยไม่ระบุ license, version, purpose และ maintenance risk
- ห้ามแก้ test ให้ผ่านด้วยการลบ assertion หรือเปลี่ยน expected behavior โดยไม่มี requirement change
- ห้ามสร้าง placeholder implementation ที่ตอบ success ทั้งที่ยังไม่ทำงาน

## 4. Required Agent Output
เมื่อจบงานต้องส่ง:
1. summary ของสิ่งที่สร้าง/แก้
2. รายการไฟล์ที่เปลี่ยน
3. API/contract ที่แตะ
4. test commands และผลที่รันจริง
5. known limitations / skipped tests
6. risks และ follow-up PR
7. PR description พร้อม acceptance checklist

## 5. Cross-Agent Coordination
- Contract Owner เป็นผู้อนุมัติ public API
- Architecture Owner เป็นผู้อนุมัติ boundary/ADR
- Native, Android, Flutter และ QA Agents ห้ามแก้ shared contract ซ้อนกัน
- ถ้าต้องแก้ไฟล์ shared ให้สร้าง Contract Change PR ก่อน แล้วจึงแตก implementation PR ตาม layer

## 6. Definition of Agent Completion
งานยังไม่ถือว่าเสร็จเพียงเพราะไฟล์ compile ได้ ต้องผ่าน behavior tests และ acceptance criteria ที่ระบุใน Phase spec ด้วย


---

# PHASE 00 — Governance, Scope and Architecture Baseline

**Objective:** กำหนดขอบเขตและล็อก contract/decision ก่อนเขียน runtime code  
**Dependencies:** ไม่มี  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- อนุมัติ ADR-001 ถึง ADR-007 หรือแก้ไขให้ตรง product goal
- แยก MVP Managed Runtime ออกจาก Full APK Virtualization
- ระบุ Android/Flutter/NDK toolchain targets และ ABI targets เป็น decision record
- กำหนด ownership, PR rules, test strategy และ requirement IDs

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-00.1 — Product Scope & Requirements: สร้าง requirement catalogue, MVP/non-goals, terminology**
- **PR-00.2 — Architecture & ADR Baseline: ยืนยัน process model, bridge model, security boundaries**
- **PR-00.3 — Contracts Index & Governance: กำหนดตำแหน่ง contract, versioning, ownership, templates**

## 3. File Ownership / Allowed Paths
- `docs/00_MASTER_ARCHITECTURE.md`
- `docs/DECISIONS.md`
- `docs/PR_WORKFLOW.md`
- `docs/TEST_STRATEGY.md`
- `docs/AGENT_HANDOFF.md`
- `docs/contracts/ (index only)`

## 4. Acceptance Criteria / Exit Gate
- [ ] Architecture review ผ่านทุก layer
- [ ] ไม่มีความขัดแย้งระหว่าง FFI/JNI/AIDL/process model
- [ ] MVP scope และ non-goals ถูกเขียนชัด
- [ ] ทุก requirement มี ID และ owner

## 5. Non-Goals / Guardrails
- ยังไม่สร้าง Native Core หรือ virtualization mechanism
- ห้ามเริ่ม implementation ที่ต้องใช้ contract ซึ่งยังไม่อนุมัติ

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---

# PHASE 01 — Repository Skeleton and Reproducible Build

**Objective:** สร้างโครง repository และคำสั่ง build/test ที่รันซ้ำได้  
**Dependencies:** Phase 00 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- จัด directory ตาม master structure เท่าที่จำเป็น
- pin toolchain versions และ document prerequisites
- เพิ่ม scripts สำหรับ format/lint/build/test ขั้นต่ำ
- สร้าง empty host/native build targets ที่ compile จริง ไม่มี fake success

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-01.1 — Repository Layout: สร้างโครงและ README/build instructions**
- **PR-01.2 — Toolchain & Build Targets: ตั้งค่า Gradle/Flutter/NDK/CMake ตาม ADR ที่อนุมัติ**
- **PR-01.3 — Local Quality Scripts: format/lint/build/unit-test scripts และ baseline test**

## 3. File Ownership / Allowed Paths
- `README.md`
- `apps/host/`
- `native/`
- `tools/build/`
- `tools/test/`
- `docs/build/`

## 4. Acceptance Criteria / Exit Gate
- [ ] clean checkout ทำตาม README แล้ว build ได้
- [ ] local quality script มี exit code ที่เชื่อถือได้
- [ ] ไม่มี dependency/version ที่ไม่ pin หรือไม่มีเหตุผล
- [ ] baseline test ผ่าน

## 5. Non-Goals / Guardrails
- ยังไม่ implement Engine lifecycle, VFS หรือ guest execution
- GitHub Actions เต็มรูปแบบยังไม่ใช่ gate บังคับหาก local scripts เพียงพอในช่วงเริ่มต้น

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---

# PHASE 02 — Flutter Host and Kotlin Host Controller

**Objective:** ทำ Host Application ให้เปิดได้และแยก UI/control facade จาก Android lifecycle  
**Dependencies:** Phase 01 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- สร้าง Flutter AOT-capable Host build configuration ตาม Flutter version ที่ pin
- สร้าง typed Dart-to-Kotlin host API
- สร้าง Kotlin Host Controller/Service binding abstraction (ยังไม่ต้องมี Engine Service จริง)
- จัดการ Activity lifecycle, permission request และ event subscription lifecycle

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-02.1 — Flutter Host Shell: app entry, navigation shell, error/loading states**
- **PR-02.2 — Typed Platform API: platform channel/Pigeon contract, serialization tests**
- **PR-02.3 — Kotlin Host Controller: lifecycle facade, permission facade, mocked Engine client**

## 3. File Ownership / Allowed Paths
- `apps/host/flutter/lib/`
- `apps/host/android/app/src/main/kotlin/`
- `apps/host/android/app/src/main/AndroidManifest.xml`
- `tests/host/`

## 4. Acceptance Criteria / Exit Gate
- [ ] แอปเปิดและปิดได้โดยไม่มี crash
- [ ] Dart ↔ Kotlin typed request/response ผ่าน tests
- [ ] recreate Activity ไม่ทำให้ listener ซ้ำหรือ leak
- [ ] mock Engine แสดง READY/ERROR/UNAVAILABLE ได้ถูกต้อง

## 5. Non-Goals / Guardrails
- ไม่เรียก libvcore จาก Dart ใน isolated profile
- ไม่เพิ่ม Hidden API bypass หรือ reflection hacks

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---

# PHASE 03 — Isolated Engine Service and AIDL IPC

**Objective:** สร้าง Engine Service แยก process และสัญญา IPC ที่ Host เรียกได้  
**Dependencies:** Phase 02 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- ประกาศ Engine Service ใน process :engine ตาม Android policy
- กำหนด AIDL request/response/callback แบบ typed และ versioned
- ทำ protocol negotiation/capability query
- ทำ bind/unbind, timeout, Binder death และ reconnect state

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-03.1 — IPC Contract: AIDL interfaces/parcelables, protocol version, error semantics**
- **PR-03.2 — Engine Service Skeleton: service process, health/status endpoint, lifecycle**
- **PR-03.3 — Host Binder Client: connection state, callback registration, binder-death handling**

## 3. File Ownership / Allowed Paths
- `apps/host/android/.../aidl/`
- `apps/host/android/.../ipc/`
- `apps/host/android/.../services/`
- `tests/ipc/`

## 4. Acceptance Criteria / Exit Gate
- [ ] ยืนยัน PID ของ Host และ Engine ต่างกัน
- [ ] Host bind แล้วอ่าน protocol/status ได้
- [ ] service restart/Binder death แจ้ง Host อย่างถูกต้อง
- [ ] callback unregister และ reconnect ไม่เกิด duplicate delivery
- [ ] invalid protocol/request ถูกปฏิเสธชัดเจน

## 5. Non-Goals / Guardrails
- ห้ามส่ง native pointers/handles ผ่าน Binder
- ห้ามใช้ Bundle เป็น contract หลัก
- ยังไม่มี guest process หรือ arbitrary APK execution

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---

# PHASE 04 — Native C ABI, JNI Bridge and libvcore

**Objective:** เชื่อม Kotlin Engine Service กับ Native Core ภายใน process เดียวกัน  
**Dependencies:** Phase 03 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- กำหนด public C ABI version 1 ตาม ADR
- สร้าง C++ shared library libvcore.so
- สร้าง JNI adapter ที่ register native methods และ convert types
- กำหนด ownership, error mapping, thread rules และ explicit initialize/shutdown

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-04.1 — C ABI Contract: headers, opaque handles, enums, errors, ownership**
- **PR-04.2 — Native Core Skeleton: CMake target, core context, deterministic error returns**
- **PR-04.3 — JNI Registration: RegisterNatives, reference/error handling, native thread rules**
- **PR-04.4 — Engine Service Integration: load/init/status/shutdown libvcore in :engine**

## 3. File Ownership / Allowed Paths
- `native/include/vortex/`
- `native/src/core/`
- `native/jni/`
- `apps/host/android/.../jni/`
- `tests/native/`
- `tests/jni/`

## 4. Acceptance Criteria / Exit Gate
- [ ] libvcore โหลดใน Engine PID เท่านั้นตาม isolated profile
- [ ] JNI smoke test เรียก C ABI ได้
- [ ] C ABI version mismatch/invalid args คืน error ที่กำหนด
- [ ] handle lifetime/double release ถูกตรวจสอบ
- [ ] JNI_OnLoad ไม่ทำ engine initialization หนัก

## 5. Non-Goals / Guardrails
- ห้าม expose C++ types/STL across ABI
- ห้ามเก็บ JNIEnv* ข้าม thread
- ห้ามอ้างว่า Dart FFI เรียก Engine process ได้

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---

# PHASE 05 — Engine Lifecycle, Session Manager and Event Bridge

**Objective:** ทำ runtime lifecycle และ session state machine ให้ทำงานครบ  
**Dependencies:** Phase 04 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- implement Engine state machine
- implement Session manager and transition validation
- define event envelope, ordering, request correlation and backpressure
- handle shutdown races, callback teardown, timeout and idempotency

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-05.1 — Engine State Machine: transitions, invalid state errors**
- **PR-05.2 — Session API: create/start/pause/resume/stop/destroy**
- **PR-05.3 — Event Queue & Callback: sequence IDs, bounded queue, callback lifecycle**
- **PR-05.4 — Lifecycle Integration: AIDL ↔ JNI ↔ Core end-to-end and race tests**

## 3. File Ownership / Allowed Paths
- `native/src/runtime/`
- `native/src/session/`
- `native/src/diagnostics/`
- `native/include/vortex/vortex_events.h`
- `apps/host/android/.../ipc/`
- `apps/host/flutter/lib/eventing/`
- `tests/runtime/`

## 4. Acceptance Criteria / Exit Gate
- [ ] ทุก valid transition ผ่าน
- [ ] ทุก invalid transition คืน error deterministically
- [ ] callback หลัง unregister/shutdown ไม่เกิด
- [ ] repeated start/stop และ Binder reconnect ผ่าน stress tests
- [ ] event ordering/correlation test ผ่าน

## 5. Non-Goals / Guardrails
- อย่าให้ callback เรียก Flutter/Dart โดยตรงจาก arbitrary native thread
- ห้ามมี unbounded event queue

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---

# PHASE 06 — Virtual File System and Storage Namespace

**Objective:** สร้าง VFS สำหรับข้อมูลที่ VORTEXION เป็นเจ้าของพร้อม durability  
**Dependencies:** Phase 05 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- define virtual root per workload/session
- implement path normalization and traversal protection
- implement app-private storage backend and metadata schema
- support quota, atomic writes, recovery/reconciliation and migrations

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-06.1 — VFS Contract & Schema: operations, namespace, metadata version**
- **PR-06.2 — Path Layer: normalize, resolve, prevent traversal/symlink escape**
- **PR-06.3 — Storage Backend: read/write/list/delete, atomic commit, quota**
- **PR-06.4 — Recovery & Migration: interrupted write, metadata mismatch, migration tests**

## 3. File Ownership / Allowed Paths
- `native/src/storage/`
- `native/src/vfs/`
- `storage/schema/`
- `storage/migration/`
- `tests/vfs/`
- `tests/storage/`

## 4. Acceptance Criteria / Exit Gate
- [ ] path traversal tests ผ่าน
- [ ] quota/no-space/permission errors ตรง contract
- [ ] interrupted write recovery ไม่ทำ metadata เสียหาย
- [ ] concurrent operations ผ่านตาม defined locking policy
- [ ] migration test จาก schema ก่อนหน้าไป schema ใหม่ผ่าน

## 5. Non-Goals / Guardrails
- VFS ใช้เฉพาะ virtual namespace ของ VORTEXION
- ไม่ใช้ PLT/GOT hooks หรือ Seccomp เป็น path mapper

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---

# PHASE 07 — Managed Package Registry and Guest Runtime

**Objective:** เพิ่ม workload descriptor, package registry และ managed guest lifecycle  
**Dependencies:** Phase 06 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- กำหนด descriptor schema และ validation
- implement register/update/remove/list package metadata
- map package/workload → session/runtime adapter
- enforce declared capabilities and storage namespace

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-07.1 — Guest Descriptor Contract: schema/version/capabilities/entrypoint**
- **PR-07.2 — Package Registry: validate, persist, duplicate/version policy**
- **PR-07.3 — Managed Runtime Adapter: guest load/start/stop through approved contract**
- **PR-07.4 — End-to-End Guest Flow: register → create session → run → stop → cleanup**

## 3. File Ownership / Allowed Paths
- `guest/api/`
- `guest/manifest/`
- `guest/registry/`
- `guest/runtime_adapter/`
- `native/src/package/`
- `tests/guest/`
- `tests/e2e/`

## 4. Acceptance Criteria / Exit Gate
- [ ] valid descriptor ถูก register และ invalid descriptor ถูก reject
- [ ] duplicate ID/version behavior ตรง spec
- [ ] capability ที่ไม่อนุญาตถูก deny
- [ ] end-to-end managed guest flow ผ่าน
- [ ] guest failure ถูก map เป็น structured error/event

## 5. Non-Goals / Guardrails
- ไม่ parse/launch arbitrary APK แล้วเรียกว่า Full Virtualization
- ไม่โหลด native plugin จาก untrusted remote source

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---

# PHASE 08 — Guest Worker Isolation and Compatibility Extensions

**Objective:** เพิ่มการแยก guest execution ตามความจำเป็นและกำหนด compatibility matrix  
**Dependencies:** Phase 07 PASS + ADR อนุมัติ  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- ทำ threat/performance review ว่า logical session isolation เพียงพอหรือไม่
- ถ้าต้องมี worker process ให้กำหนด Android component/process topology และ IPC contract
- กำหนด storage/capability boundary และ crash recovery
- สร้าง compatibility matrix เฉพาะ supported workload/API set

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-08.1 — Isolation Feasibility & ADR: compare in-process session vs worker process**
- **PR-08.2 — Worker IPC Contract: typed request/callback and identity model (only if approved)**
- **PR-08.3 — Worker Lifecycle: start/stop/death/restart/resource limits**
- **PR-08.4 — Compatibility Matrix & Tests: enumerate verified and unsupported cases**

## 3. File Ownership / Allowed Paths
- `guest/process/`
- `apps/host/android/.../services/`
- `apps/host/android/.../aidl/`
- `docs/compatibility/`
- `tests/process/`
- `tests/compatibility/`

## 4. Acceptance Criteria / Exit Gate
- [ ] ADR ระบุเหตุผลเลือก isolation model
- [ ] worker crash ไม่ทำ Engine/Host crash โดยไม่จำเป็น
- [ ] caller identity and permissions verified
- [ ] supported matrix มีผลทดสอบจริงในแต่ละ Android API/ABI ที่ระบุ

## 5. Non-Goals / Guardrails
- การแยก process ไม่เท่ากับ UID sandbox โดยอัตโนมัติ
- ห้ามประกาศ compatibility ที่ไม่มี test evidence
- หากไม่มีเหตุผลเชิง requirement ให้คง logical guest session ต่อไป

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---

# PHASE 09 — Security, Reliability, Performance and Observability

**Objective:** ทำ hardening และพิสูจน์ behavior ภายใต้ failure/stress  
**Dependencies:** Phase 08 PASS หรือ ADR กำหนด target  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- complete threat model and attack surface review
- validate all IPC/native inputs and capability enforcement
- add structured diagnostics/redaction
- test service death, storage corruption, overload, concurrency and resource ceilings
- measure baseline and approve performance targets

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-09.1 — Threat Model & Input Hardening: trust boundaries, validation, abuse limits**
- **PR-09.2 — Reliability & Recovery: process death, retry/idempotency, storage recovery**
- **PR-09.3 — Diagnostics: structured logs, metrics, redaction, export policy**
- **PR-09.4 — Performance & Stress: benchmark suite, p50/p95, memory, backlog limits**

## 3. File Ownership / Allowed Paths
- `docs/security/`
- `native/src/diagnostics/`
- `apps/host/android/`
- `tests/security/`
- `tests/reliability/`
- `tests/performance/`

## 4. Acceptance Criteria / Exit Gate
- [ ] ทุก public boundary มี negative tests
- [ ] no secret leakage in logs
- [ ] stress/recovery suite ผ่าน
- [ ] performance report ใช้ target device/sample size ที่ระบุ
- [ ] thresholds ได้รับอนุมัติและบังคับใช้ใน test

## 5. Non-Goals / Guardrails
- ไม่เพิ่ม stealth/anti-inspection behavior
- ไม่ใช้ obfuscation เป็น security boundary

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---

# PHASE 10 — Release Engineering, Migration and Operations

**Objective:** เตรียม release candidate, upgrade path, rollback และ operations runbook  
**Dependencies:** Phase 09 PASS  
**Status:** NOT STARTED (baseline proposal)

## 1. ผลลัพธ์ที่ต้องส่งมอบ
- กำหนด versioning ของ app, protocol, C ABI, schema และ guest descriptor
- สร้าง release build/signing process ตาม secure handling
- สร้าง migration/rollback/recovery runbook
- จัดทำ support matrix, known limitations และ release checklist

## 2. PR Breakdown (ทำตามลำดับ)
- **PR-10.1 — Version Policy: semantic/version compatibility rules**
- **PR-10.2 — Release Build & Artifact Checks: reproducible release build and symbol policy**
- **PR-10.3 — Migration/Rollback: schema compatibility and recovery validation**
- **PR-10.4 — Operations Docs & Release Candidate: runbook, known limitations, final gates**

## 3. File Ownership / Allowed Paths
- `docs/release/`
- `docs/operations/`
- `tools/build/`
- `tools/test/`
- `storage/migration/`

## 4. Acceptance Criteria / Exit Gate
- [ ] release build สำเร็จจาก clean checkout
- [ ] version compatibility checks ผ่าน
- [ ] migration/rollback ทดสอบได้
- [ ] crash/diagnostic collection ผ่าน privacy review
- [ ] support matrix และ limitations ตรงกับ evidence

## 5. Non-Goals / Guardrails
- binary updates ผ่าน Android package update
- ไม่มี hot-swap AOT/native library เป็น release assumption

## 6. Required Test Evidence
ทุก PR ต้องแนบ exact command, toolchain version, environment, test result และ artifact/log ที่จำเป็น โดยไม่มี secrets ส่วนรายงานปิด Phase ให้ใช้ `TEMPLATES/PHASE_REPORT_TEMPLATE.md` และระบุผล Exit Gate เป็น PASS / FAIL / BLOCKED

## 7. Phase Handoff
Phase ถัดไปเริ่มได้เมื่อ Exit Gate ของ Phase นี้เป็น PASS และ contract/ADR ที่ Phase ถัดไปต้องใช้อยู่ในสถานะ approved เท่านั้น หาก Gate ไม่ผ่าน ให้เปิด fix PR ใน Phase เดิม ห้ามข้ามไปทำ implementation ที่พึ่งพาพฤติกรรมซึ่งยังไม่ผ่านการทดสอบ


---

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
