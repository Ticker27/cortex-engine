# Integration Inventory — Baseline `ea41dc3`

**Baseline:** `ea41dc37d64b184d546a6f7c268e5b27dbc1e697`  
**Inventory date:** 2026-12-10 21:19–21:45 +07:00  
**Method:** tracked-file inventory, `git diff`, source inspection, call-point register, manifest/process declarations, JNI table, import scan.  
**Limitations:** read-only; no build, install, runtime trace, or branch creation. Statuses reflect source/evidence at this baseline only.

## Status vocabulary

- **IMPLEMENTED** — source exists for the path.
- **VERIFIED** — test/device evidence confirms behavior at this baseline.
- **PARTIAL** — some paths work; coverage or correctness incomplete.
- **STUB** — structure/placeholder only.
- **UNKNOWN** — insufficient evidence.

## 0. Repository state

| Check | Result |
|---|---|
| Branch | `fix/phase-1.1-callflow-guard` |
| HEAD | `ea41dc37d64b184d546a6f7c268e5b27dbc1e697` |
| Tracked runtime files (`engine/`, `host/`, `samples/`) | 67 |
| Tracked diff at baseline | none |
| Working-tree tracked change | `tools/audit.py` only (allowlist, authorized) |
| Runtime source changes | **none** |
| Branch `ai/control/phase-1` | **not created** |

## 1. Runtime source that exists

| Module | Path | Role | Status |
|---|---|---|---|
| API | `engine/api` | `EngineContract`, `IEngine`, `IIoPolicy`, `IClientConfig`, `ISlot`, `EngineServices` | IMPLEMENTED |
| Core | `engine/core` | process role, registry, slots, policy, package/storage, proxy bridge, guest runtime | IMPLEMENTED / PARTIAL |
| Stub | `engine/stub` | providers, activities, services, receiver, VPN, daemon | IMPLEMENTED structurally; many behaviors PARTIAL/STUB |
| Native | `engine/native` | `libcortex.so`, JNI, inline hook, io policy | PARTIAL (device evidence from R1) |
| Host | `host/android`, `host/lib` | Flutter host, MethodChannel, UI | PARTIAL (direct Core access) |
| Sample | `samples/guest` | guest smoke probe | VERIFIED on R1 device |

## 2. API and contract that exist

| Contract | File | Key content | Status |
|---|---|---|---|
| Wire contract | `engine/api/src/main/kotlin/com/cortex/engine/api/EngineContract.kt:12–58` | VERSION=2, attach/resolve/ping, keys, RESULT 0–7 | IMPLEMENTED; static 22/22 VERIFIED; runtime NOT VERIFIED |
| Engine API | `engine/api/src/main/kotlin/com/cortex/engine/api/IClientConfig.kt:1–30` | `IEngine`, `IClientConfig` | IMPLEMENTED |
| IO policy API | `engine/api/src/main/kotlin/com/cortex/engine/api/IIoPolicy.kt:1–39` | rules, UID, translate/deny | IMPLEMENTED; semantics PARTIAL |
| Slot API | `engine/api/src/main/kotlin/com/cortex/engine/api/ISlot.kt:1–27` | `ISlot`, `SlotResult`, `ISlotAllocator` | IMPLEMENTED; no production acquire |
| Service names | `engine/api/src/main/kotlin/com/cortex/engine/api/EngineServices.kt` | manager name list | IMPLEMENTED; all bound to PingBinder |

## 3. Callers and call points

| Call point | Entry | Current behavior | Status |
|---|---|---|---|
| CP-HOST-001 | Dart → MethodChannel `cortex/engine` | untyped maps, direct calls | PARTIAL |
| CP-HOST-002 | `HostApp.attachBaseContext` → `Engine.install` | every process installs | IMPLEMENTED |
| CP-HOST-003 | `MainActivity` / `TestReceiver` → Core objects | bypasses API | **VIOLATION** for Foundation Slice target |
| CP-CTRL-001 | `SystemCallProvider.call` → resolve | only resolve | PARTIAL |
| CP-SERVICE-001 | `EngineServer.start` → PingBinder | placeholder binders | **STUB** |
| CP-API-001 | `Engine.onClientAttached` | delegates to bootstrap | IMPLEMENTED |
| CP-PROV-001/002 | ProxyContentProvider → ProxyBridge attach | positive path verified on p0 | IMPLEMENTED/PARTIAL |
| CP-GUEST-001 | `ClientBootstrap.attach` | native/rules/hooks/instrumentation | IMPLEMENTED; p1–p3 unverified |
| CP-NATIVE-001 | `Native` JNI | 9 methods registered | IMPLEMENTED/PARTIAL |
| CP-ACT-001/002 | ActivityThreadPatcher / EngineInstrumentation | context swap | IMPLEMENTED; failure propagation partial |
| CP-LAUNCH-001 | `GuestLauncher.launch/attach` | caller supplies slot | IMPLEMENTED (manual slot) |
| CP-SLOT-001 | `SlotAllocator.acquire/release` | no production caller | **STUB / not wired** |
| CP-IO-001 | native hooks → kernel | 6 symbols; residuals | PARTIAL |
| CP-STORAGE-001 | RootLayout prepare/logs | current layout only | IMPLEMENTED |
| CP-PKG-001 | AppInstaller / PackageRepository | install/index/remove | PARTIAL |
| CP-HEALTH-001 | guest → server health | **no call point** | **STUB/MISSING** |

## 4. Process ownership and IPC boundary

| Process | Evidence | Owner state | Status |
|---|---|---|---|
| `com.cortex` | `host/android/app/src/main/AndroidManifest.xml:7, 15, 32`; `HostApp.kt:15–18` | process-local `Engine`, currently used by UI | PARTIAL — not authoritative |
| `com.cortex:engine` | `engine/stub/src/main/AndroidManifest.xml:21–24`; `Engine.roleOf` | `EngineServer`, registry, PackageRepository | IMPLEMENTED structurally; PingBinder STUB |
| `com.cortex:p0..p3` | stub manifest providers/activities; `Engine.kt:27–31` | slot process, attach, guest context | p0 VERIFIED on R1; p1–p3 NOT VERIFIED |
| IPC | `ContentResolver.call` → `SystemCallProvider` / `ProxyContentProvider` | Bundle V2 | IMPLEMENTED; typed status/list/logs missing |

**No cross-process shared mutable state exists.** Each process has its own `Engine` singleton.

## 5. Host/UI direct Core calls

| File | Direct access | Status |
|---|---|---|
| `MainActivity.kt:6–10` | imports `Engine`, `ActivityThreadPatcher`, `GuestLauncher`, `AppInstaller`, `PackageRepository` | VIOLATION for Phase 1A target |
| `MainActivity.kt:35, 43, 53, 65, 74, 79, 88, 107–119` | logs/translate/install/launch/status/apps from local Core | VIOLATION |
| `TestReceiver.kt:8–10, 44–75` | `GuestLauncher`, `AppInstaller`, `PackageRepository` | test-only path, still direct |
| `HostApp.kt:5, 17, 22` | bootstrap install/role check | legitimate process bootstrap |

## 6. Process-local state (not shared)

| State | File | Scope | Risk |
|---|---|---|---|
| `Engine` singleton | `Engine.kt:25–52` | per process | UI can present local state as if server state |
| `Engine.registry` | `Engine.kt:49`; `InMemoryServiceRegistry` | per process | PingBinder names only |
| `Engine.slots` | `Engine.kt:50`; `SlotAllocatorImpl.kt:36–59` | per process | not owned by `:engine` |
| `Engine.io` / `hooks` | `Engine.kt:51–52` | per process | rules not shared |
| `EngineServer.started` | `EngineServer.kt:18–33` | `:engine` | only server process |
| `PackageRepository.lock` | `PackageRepository.kt:24–28` | JVM only | no interprocess lock |

## 7. Stubs and placeholders

| Item | Evidence | Status |
|---|---|---|
| `PingBinder` for every service | `EngineServer.kt:21–30` | **STUB** — ping only, no manager semantics |
| `SlotAllocator` production use | `SlotAllocatorImpl.kt:40–59`; no caller found | **STUB / not wired** |
| Guest→server health/result | CP-HEALTH-001 missing | **STUB/MISSING** |
| Manager implementations | `EngineServices.ALL` | **STUB** |
| Prototype `InternalWebBrowser` | mapping PG-01 | **MISSING** |
| Prototype `FileProvider` | mapping PG-02 | **MISSING** |
| 13 prototype JNI semantics | `NATIVE_PARITY_INVESTIGATION.md` | **UNKNOWN** (12), 1 PROBABLE |
| Firebase/GMS runtime behavior | classification doc | **UNVERIFIED** |

## 8. Services and managers without implementation

| Service name | Current binding | Real manager? |
|---|---|---|
| all `EngineServices.ALL` | `PingBinder(name)` (`EngineServer.kt:26–29`) | **NO — STUB** |
| Prototype manager semantics | not recovered | **UNKNOWN** |

No service may be reported as implemented from its presence in `EngineServices.ALL`.

## 9. JNI / Native / Dart / Android connection

| Layer | Current link | Status |
|---|---|---|
| JNI | `Native.kt:30–68`; `jni_bridge.cpp:242–254` registers 9 Cortex methods | IMPLEMENTED; prototype has 13 custom methods, semantics UNKNOWN |
| Native hooks | 6 symbols installed; R1 device p0 survived after faccessat2 fix | PARTIAL / R1 VERIFIED for attach + guest start |
| Dart/Flutter | MethodChannel `cortex/engine` in `host/lib/main.dart`; untyped | PARTIAL; prototype channel UNKNOWN |
| Android components | stub manifest P0–P3 providers/activities/services/jobs; proxy bridge | IMPLEMENTED structure; many components no behavior |
| Guest context | `GuestContext.kt:37–60, 186–190`; instrumentation `:23–49` | PARTIAL; wrap failure not propagated |
| Storage | `RootLayout.prepare` current layout; no migration | IMPLEMENTED current; migration not implemented |

## 10. UNKNOWN items requiring evidence

1. Prototype MethodChannel name(s), methods, payloads (OQ-01, PG-04).
2. 13 custom JNI method semantics (12 UNKNOWN; OQ-02, PG-03).
3. `.mytext` / RWX / dynamic branch purpose (OQ-04, PG-09).
4. 44 `.init_array` constructors (OQ-03).
5. Slot allocation/release/generation semantics (OQ-06, PG-05).
6. Prototype guest storage/install paths (OQ-07, PG-06).
7. `SystemCallProvider` contract beyond name (OQ-08).
8. Daemon/VPN behavior (OQ-09, PG-08).
9. Service manager semantics (PG-07).
10. Firebase/GMS runtime role (PG-10).
11. Permission request/check/API usage (`PERMISSION_MATRIX.md`).
12. Prototype endpoints' semantics (OQ-11).
13. Whether any unauthorized integration exists beyond this baseline.

## 11. Conclusion

- Runtime source is **IMPLEMENTED at baseline**, but the full prototype integration is **not identified**.
- Only static audits and R1 p0 device evidence exist; there is no new runtime integration in the working tree.
- The Architect statement that integration was incorporated without authorization is **NOT VERIFIED** by source or test at this baseline.
- Phase 1A must not claim installation/slot/migration/native/guest integration is complete.
